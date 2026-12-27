package com.vitalflow.app.data.account;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import com.bumptech.glide.Glide;
import com.bumptech.glide.signature.ObjectKey;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;

/**
 * The profile photo (docs/design/lumen-v5-profile-photo.html): the person's own (cropped, kept on
 * the phone and, small, in the backup), the Google account's photo, or none (the first letter).
 * Changes are marked for the next sync, which keeps one small copy in the cloud.
 */
public final class ProfilePhoto {

    public enum Mode { CUSTOM, GOOGLE, NONE }

    /** Cloud collection holding the photo document (removed with the account). */
    public static final String CLOUD_COLLECTION = "profile";
    private static final String PREFS = "vital_prefs";
    private static final String KEY_MODE = "profile_photo_mode";
    private static final String KEY_UPDATED = "profile_photo_updated";
    private static final String KEY_PENDING = "profile_photo_pending";
    private static final String FILE = "profile_photo.jpg";
    /** Size kept on the phone; the backup gets a smaller copy (about 20 KB). */
    public static final int SIZE = 512;
    private static final int BACKUP_SIZE = 256;

    private ProfilePhoto() {
    }

    /** What to show, from the saved choice: an own photo needs its file; removed stays removed. */
    static Mode choose(@Nullable String stored, boolean hasGoogle, boolean fileExists) {
        Mode fallback = hasGoogle ? Mode.GOOGLE : Mode.NONE;
        if (stored == null) return fallback;
        switch (stored) {
            case "CUSTOM":
                return fileExists ? Mode.CUSTOM : fallback;
            case "NONE":
                return Mode.NONE;
            case "GOOGLE":
                return fallback;
            default:
                return fallback;
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static File file(Context c) {
        return new File(c.getFilesDir(), FILE);
    }

    @Nullable
    public static Uri googlePhoto() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null ? user.getPhotoUrl() : null;
    }

    public static Mode mode(Context c) {
        return choose(prefs(c).getString(KEY_MODE, null), googlePhoto() != null, file(c).isFile());
    }

    /** Shows the photo in {@code image}, or the letter in {@code initial} when there is none. */
    public static void show(Context c, ImageView image, View initial) {
        Mode mode = mode(c);
        boolean photo = mode != Mode.NONE;
        image.setVisibility(photo ? View.VISIBLE : View.GONE);
        initial.setVisibility(photo ? View.INVISIBLE : View.VISIBLE);
        if (mode == Mode.CUSTOM) {
            // Cut round in the picture itself: the view's circle mask can be skipped while a page slides in.
            Glide.with(image).load(file(c)).signature(new ObjectKey(prefs(c).getLong(KEY_UPDATED, 0)))
                    .circleCrop().into(image);
        } else if (mode == Mode.GOOGLE) {
            Glide.with(image).load(googlePhoto()).circleCrop().into(image);
        } else {
            Glide.with(image).clear(image);
        }
    }

    /** Saves a cropped photo as the person's own. */
    @WorkerThread
    public static void saveOwn(Context c, Bitmap square) throws IOException {
        Bitmap sized = Bitmap.createScaledBitmap(square, SIZE, SIZE, true);
        try (FileOutputStream out = new FileOutputStream(file(c))) {
            sized.compress(Bitmap.CompressFormat.JPEG, 90, out);
        }
        changed(c, Mode.CUSTOM);
    }

    /** "Use your Google photo" or "Remove photo". The own photo's file stays until replaced (for Undo). */
    public static void setMode(Context c, Mode mode) {
        changed(c, mode);
    }

    private static void changed(Context c, Mode mode) {
        prefs(c).edit().putString(KEY_MODE, mode.name()).putLong(KEY_UPDATED, System.currentTimeMillis())
                .putBoolean(KEY_PENDING, true).apply();
    }

    /** How things stood before a change, so Undo can put them back. */
    public record Snapshot(@Nullable String mode, @Nullable byte[] bytes) {
    }

    @WorkerThread
    public static Snapshot snapshot(Context c) {
        byte[] bytes = null;
        if (file(c).isFile()) {
            try {
                bytes = Files.readAllBytes(file(c).toPath());
            } catch (IOException e) {
                bytes = null;
            }
        }
        return new Snapshot(prefs(c).getString(KEY_MODE, null), bytes);
    }

    @WorkerThread
    public static void restore(Context c, Snapshot s) throws IOException {
        if (s.bytes() != null) {
            try (FileOutputStream out = new FileOutputStream(file(c))) {
                out.write(s.bytes());
            }
        }
        SharedPreferences.Editor e = prefs(c).edit().putLong(KEY_UPDATED, System.currentTimeMillis())
                .putBoolean(KEY_PENDING, true);
        if (s.mode() == null) e.remove(KEY_MODE); else e.putString(KEY_MODE, s.mode());
        e.apply();
    }

    // --- Backup (SyncRepository) ---

    public static boolean pending(Context c) {
        return prefs(c).getBoolean(KEY_PENDING, false);
    }

    public static long updated(Context c) {
        return prefs(c).getLong(KEY_UPDATED, 0);
    }

    @Nullable
    public static String storedMode(Context c) {
        return prefs(c).getString(KEY_MODE, null);
    }

    /** The own photo as a small JPEG in Base64 for the backup, or null when it isn't the own photo. */
    @Nullable
    @WorkerThread
    public static String backupImage(Context c) {
        if (mode(c) != Mode.CUSTOM) return null;
        Bitmap full = BitmapFactory.decodeFile(file(c).getPath());
        if (full == null) return null;
        Bitmap small = Bitmap.createScaledBitmap(full, BACKUP_SIZE, BACKUP_SIZE, true);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        small.compress(Bitmap.CompressFormat.JPEG, 80, out);
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    /** The backup's copy was uploaded: nothing pending, unless it changed again meanwhile. */
    public static void uploaded(Context c, long sentUpdated) {
        if (updated(c) == sentUpdated) prefs(c).edit().putBoolean(KEY_PENDING, false).apply();
    }

    /** A newer photo from the backup (another phone, or after reinstalling). */
    @WorkerThread
    public static void restoreFromBackup(Context c, @Nullable String mode, @Nullable String image, long updated)
            throws IOException {
        if (image != null) {
            byte[] bytes = Base64.decode(image, Base64.NO_WRAP);
            try (FileOutputStream out = new FileOutputStream(file(c))) {
                out.write(bytes);
            }
        }
        SharedPreferences.Editor e = prefs(c).edit().putLong(KEY_UPDATED, updated).putBoolean(KEY_PENDING, false);
        if (mode == null) e.remove(KEY_MODE); else e.putString(KEY_MODE, mode);
        e.apply();
    }

    /** Erased with the account's data on this phone. */
    public static void deleteFile(Context c) {
        File f = file(c);
        if (f.exists() && !f.delete()) f.deleteOnExit();
    }
}
