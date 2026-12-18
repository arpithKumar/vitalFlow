package com.vitalflow.app.ui.profile;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.os.BundleCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LifecycleOwner;

import com.vitalflow.app.R;
import com.vitalflow.app.data.account.ProfilePhoto;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.FileShareUtils;
import com.vitalflow.app.utils.UiUtils;

import java.io.File;
import java.io.IOException;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Changing the profile photo from Settings: the short menu, the camera or the photo picker (no
 * permission needed for either), Fit your photo, then saved at once with "Photo updated · Undo".
 * Made in the fragment's onCreate so the camera's and picker's answers arrive after a recreation.
 */
final class ProfilePhotoFlow {

    private static final String TAG = "ProfilePhoto";
    private static final String KEY_CAMERA = "photo_camera_uri";

    private final Fragment fragment;
    private final ActivityResultLauncher<PickVisualMediaRequest> picker;
    private final ActivityResultLauncher<Uri> camera;
    private final CompositeDisposable disposables = new CompositeDisposable();
    @Nullable private Uri cameraPhoto;
    @Nullable private Runnable onChanged;
    @Nullable private View snackbarRoot;

    ProfilePhotoFlow(Fragment fragment, @Nullable Bundle savedState) {
        this.fragment = fragment;
        if (savedState != null) cameraPhoto = BundleCompat.getParcelable(savedState, KEY_CAMERA, Uri.class);
        picker = fragment.registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
            if (uri != null) PhotoCropDialog.show(fragment.getChildFragmentManager(), uri);
        });
        camera = fragment.registerForActivityResult(new ActivityResultContracts.TakePicture(), taken -> {
            if (Boolean.TRUE.equals(taken) && cameraPhoto != null) {
                PhotoCropDialog.show(fragment.getChildFragmentManager(), cameraPhoto);
            }
        });
    }

    /** Once the view exists: the menu's and crop's answers, and what to redraw after a change. */
    void attach(LifecycleOwner viewOwner, View root, Runnable redraw) {
        onChanged = redraw;
        snackbarRoot = root;
        PhotoMenuSheet.listen(fragment.getChildFragmentManager(), viewOwner, this::onChoice);
        PhotoCropDialog.listen(fragment.getChildFragmentManager(), viewOwner, this::saveCropped);
    }

    void detach() {
        disposables.clear();
        onChanged = null;
        snackbarRoot = null;
    }

    void saveState(Bundle out) {
        if (cameraPhoto != null) out.putParcelable(KEY_CAMERA, cameraPhoto);
    }

    void openMenu() {
        PhotoMenuSheet.show(fragment.getChildFragmentManager());
    }

    private void onChoice(PhotoMenuSheet.Choice choice) {
        Context c = fragment.requireContext();
        switch (choice) {
            case TAKE -> {
                try {
                    File file = FileShareUtils.newScanFile(c, "profile_");
                    cameraPhoto = FileShareUtils.uriFor(c, file);
                    camera.launch(cameraPhoto);
                } catch (IOException | android.content.ActivityNotFoundException e) {
                    AppLog.warn(TAG, "Camera not opened", e);
                    Toast.makeText(c, R.string.photo_failed, Toast.LENGTH_SHORT).show();
                }
            }
            case CHOOSE -> picker.launch(new PickVisualMediaRequest.Builder()
                    .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
            case GOOGLE -> change(ctx -> ProfilePhoto.setMode(ctx, ProfilePhoto.Mode.GOOGLE), R.string.photo_updated);
            case REMOVE -> change(ctx -> ProfilePhoto.setMode(ctx, ProfilePhoto.Mode.NONE), R.string.photo_removed);
        }
    }

    private interface Change {
        void apply(Context c) throws IOException;
    }

    private void saveCropped(File cropped) {
        change(ctx -> {
            Bitmap square = BitmapFactory.decodeFile(cropped.getPath());
            if (square == null) throw new IOException("Cropped photo missing");
            ProfilePhoto.saveOwn(ctx, square);
            if (!cropped.delete()) AppLog.warn(TAG, "Cropped copy not deleted");
        }, R.string.photo_updated);
    }

    /** Applies a change off the main thread, redraws, and offers Undo for a moment. */
    private void change(Change change, int message) {
        Context app = fragment.requireContext().getApplicationContext();
        disposables.add(Single.fromCallable(() -> {
                    ProfilePhoto.Snapshot before = ProfilePhoto.snapshot(app);
                    change.apply(app);
                    return before;
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(before -> {
                    if (onChanged != null) onChanged.run();
                    if (snackbarRoot == null) return;
                    Context c = snackbarRoot.getContext();
                    UiUtils.showCustomSnackbar(snackbarRoot, c, c.getString(message),
                            ContextCompat.getColor(c, R.color.lumen_ink), ContextCompat.getColor(c, R.color.lumen_signal),
                            R.drawable.ic_tb_check, null, c.getString(R.string.photo_undo), v -> undo(app, before));
                }, e -> {
                    AppLog.error(TAG, "Photo not changed", e);
                    Toast.makeText(app, R.string.photo_failed, Toast.LENGTH_SHORT).show();
                }));
    }

    private void undo(Context app, ProfilePhoto.Snapshot before) {
        disposables.add(Single.fromCallable(() -> {
                    ProfilePhoto.restore(app, before);
                    return true;
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(done -> {
                    if (onChanged != null) onChanged.run();
                }, e -> AppLog.error(TAG, "Photo change not undone", e)));
    }
}
