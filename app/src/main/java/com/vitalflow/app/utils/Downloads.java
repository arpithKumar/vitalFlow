package com.vitalflow.app.utils;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Saves an exported file into the phone's Downloads folder. That needs no permission from Android 10
 * on; before it, the app has no storage permission, so exports are shared instead
 * ({@link ExportDelivery}).
 */
public final class Downloads {

    public interface Writer {
        void write(OutputStream out) throws IOException;
    }

    private Downloads() {
    }

    public static boolean isAvailable() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
    }

    /** Writes the file into Downloads and returns its address; nothing is left behind if writing fails. */
    @RequiresApi(Build.VERSION_CODES.Q)
    @NonNull
    public static Uri save(Context context, String fileName, String mime, Writer writer) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        // Hidden from other apps until it is complete.
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException("Downloads entry not made");
        try (OutputStream out = resolver.openOutputStream(uri)) {
            if (out == null) throw new IOException("Downloads entry not writable");
            writer.write(out);
        } catch (IOException | RuntimeException e) {
            resolver.delete(uri, null, null);
            throw e;
        }
        ContentValues done = new ContentValues();
        done.put(MediaStore.MediaColumns.IS_PENDING, 0);
        resolver.update(uri, done, null, null);
        return uri;
    }
}
