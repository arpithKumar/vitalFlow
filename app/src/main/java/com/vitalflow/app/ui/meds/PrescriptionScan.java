package com.vitalflow.app.ui.meds;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.util.Pair;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.os.BundleCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.R;
import com.vitalflow.app.ai.safety.AiException;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.utils.BitmapUtils;
import com.vitalflow.app.utils.FileShareUtils;

import java.util.List;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.function.Supplier;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Photograph a prescription, keep a copy with the app's files, and let Gemini read the name,
 * dosage and frequency into a new medication sheet. Create it in the fragment's onCreate (it
 * registers the camera launcher) and call {@link #release()} from onDestroyView.
 */
final class PrescriptionScan {

    private static final String TAG = "PrescriptionScan";
    private static final String KEY_PHOTO = "prescription_scan_photo";

    private final Fragment fragment;
    private final Supplier<GeminiRepository> gemini;
    private final ActivityResultLauncher<Uri> camera;
    private final CompositeDisposable work = new CompositeDisposable();
    @Nullable private Uri photo;
    @Nullable private AlertDialog loading;

    /** @param gemini read when a photo is ready (the fragment's view model exists by then) */
    PrescriptionScan(Fragment fragment, Supplier<GeminiRepository> gemini, @Nullable Bundle savedState) {
        this.fragment = fragment;
        this.gemini = gemini;
        // Android may close the app while the camera is open; the photo's address must survive that.
        if (savedState != null) photo = BundleCompat.getParcelable(savedState, KEY_PHOTO, Uri.class);
        camera = fragment.registerForActivityResult(new ActivityResultContracts.TakePicture(), taken -> {
            if (taken && photo != null) analyze(photo);
        });
    }

    void saveState(Bundle out) {
        if (photo != null) out.putParcelable(KEY_PHOTO, photo);
    }

    void start() {
        try {
            File file = FileShareUtils.newScanFile(fragment.requireContext(), "scan_");
            photo = FileShareUtils.uriFor(fragment.requireContext(), file);
            camera.launch(photo);
        } catch (IOException | IllegalArgumentException e) {
            AppLog.error(TAG, "Camera not started", e);
            Toast.makeText(fragment.getContext(), R.string.scan_camera_error, Toast.LENGTH_SHORT).show();
        }
    }

    /** Cancels a scan in progress (its result has no screen to go to) and closes the loading dialog. */
    void release() {
        work.clear();
        if (loading != null) loading.dismiss();
        loading = null;
    }

    private void analyze(Uri taken) {
        showLoading();
        android.content.Context app = fragment.requireContext().getApplicationContext();
        work.add(Single.fromCallable(() -> {
                    File kept = keepCopy(app, taken);
                    Bitmap bitmap = BitmapUtils.decodeSampledBitmap(app.getContentResolver(), taken, 800, 800);
                    return new Pair<>(bitmap, kept);
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(pair -> read(pair.first, pair.second), error -> {
                    AppLog.error(TAG, "Prescription photo not processed", error);
                    dismissLoading();
                    Toast.makeText(fragment.getContext(), R.string.scan_processing_error, Toast.LENGTH_SHORT).show();
                }));
    }

    private void read(Bitmap bitmap, File kept) {
        gemini.get().analyzePrescription(bitmap, new GeminiRepository.PrescriptionCallback() {
            @Override
            public void onSuccess(List<GeminiRepository.PrescriptionResult> medicines) {
                onMain(() -> {
                    dismissLoading();
                    if (fragment.getView() == null) return;
                    String uri = Uri.fromFile(kept).toString();
                    // One medicine opens its sheet; several are listed first, to choose which to add.
                    if (medicines.size() == 1) {
                        AddMedBottomSheet.showScanned(fragment.getChildFragmentManager(), medicines, 0, uri);
                    } else {
                        ScanFoundSheet.show(fragment.getChildFragmentManager(), medicines, uri);
                    }
                });
            }

            @Override
            public void onError(Throwable t) {
                // Nothing will refer to the copy, so it goes.
                if (!kept.delete()) AppLog.warn(TAG, "Unused prescription copy not deleted");
                onMain(() -> {
                    dismissLoading();
                    Toast.makeText(fragment.getContext(), AiException.messageFor(t), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    /** The photo is copied into the app's own files, where the medication keeps pointing to it. */
    private static File keepCopy(android.content.Context context, Uri source) throws IOException {
        File copy = new File(context.getFilesDir(), "rx_" + System.currentTimeMillis() + ".jpg");
        try (InputStream in = context.getContentResolver().openInputStream(source);
             OutputStream out = new FileOutputStream(copy)) {
            if (in == null) throw new IOException("Photo could not be opened");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        } catch (IOException e) {
            if (!copy.delete()) AppLog.warn(TAG, "Partial copy not deleted");
            throw e;
        }
        return copy;
    }

    private void onMain(Runnable action) {
        if (fragment.getActivity() != null) fragment.getActivity().runOnUiThread(action);
    }

    @SuppressLint("InflateParams")
    private void showLoading() {
        if (loading == null) {
            loading = new MaterialAlertDialogBuilder(fragment.requireContext())
                    .setView(fragment.getLayoutInflater().inflate(R.layout.dialog_loading, null))
                    .setCancelable(false).create();
            if (loading.getWindow() != null) loading.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        loading.show();
    }

    private void dismissLoading() {
        if (loading != null && loading.isShowing()) loading.dismiss();
    }
}
