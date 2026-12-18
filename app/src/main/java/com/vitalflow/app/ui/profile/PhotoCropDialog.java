package com.vitalflow.app.ui.profile;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.core.os.BundleCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.LifecycleOwner;

import com.vitalflow.app.R;
import com.vitalflow.app.data.account.ProfilePhoto;
import com.vitalflow.app.databinding.DialogPhotoCropBinding;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.BitmapUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.function.Consumer;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * "Fit your photo": full screen, the chosen photo under a circle. Use photo writes the circle (as a
 * square) to a cache file and hands it back; the photo itself is saved by {@link ProfilePhotoFlow}.
 */
public class PhotoCropDialog extends DialogFragment {

    private static final String TAG = "PhotoCrop";
    private static final String REQUEST = "photo_cropped";
    private static final String ARG_URI = "uri";
    private static final String KEY_FILE = "file";

    private DialogPhotoCropBinding binding;
    private final CompositeDisposable disposables = new CompositeDisposable();

    static void show(FragmentManager fm, Uri photo) {
        if (fm.isStateSaved() || fm.findFragmentByTag(TAG) != null) return;
        PhotoCropDialog d = new PhotoCropDialog();
        Bundle args = new Bundle();
        args.putParcelable(ARG_URI, photo);
        d.setArguments(args);
        d.show(fm, TAG);
    }

    static void listen(FragmentManager fm, LifecycleOwner owner, Consumer<File> onCropped) {
        fm.setFragmentResultListener(REQUEST, owner, (key, result) -> {
            String path = result.getString(KEY_FILE);
            if (path != null) onCropped.accept(new File(path));
        });
    }

    static File croppedFile(android.content.Context c) {
        return new File(c.getCacheDir(), "profile_crop.jpg");
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NO_TITLE, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog d = super.onCreateDialog(savedInstanceState);
        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            // The dark screen is the window's own background (no second layer drawn over it).
            w.setBackgroundDrawableResource(R.color.lumen_crop_bg);
        }
        return d;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = DialogPhotoCropBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        int base = binding.cropRoot.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(binding.cropRoot, (v, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(v.getPaddingLeft(), base + bars.top, v.getPaddingRight(), base + bars.bottom);
            return insets;
        });
        binding.btnCropClose.setOnClickListener(v -> dismiss());
        binding.btnCropReset.setOnClickListener(v -> {
            binding.cropView.reset();
            binding.sliderZoom.setValue(1f);
        });
        binding.sliderZoom.addOnChangeListener((s, value, fromUser) -> {
            if (fromUser) binding.cropView.setZoom(value);
        });
        binding.cropView.setZoomListener(z -> binding.sliderZoom.setValue(Math.max(1f, Math.min(4f, z))));
        binding.btnCropUse.setEnabled(false);
        binding.btnCropUse.setOnClickListener(v -> use());

        Uri uri = BundleCompat.getParcelable(requireArguments(), ARG_URI, Uri.class);
        android.content.Context app = requireContext().getApplicationContext();
        disposables.add(Single.fromCallable(() -> {
                    Bitmap b = BitmapUtils.decodeUpright(app.getContentResolver(), uri, 2048, 2048);
                    if (b == null) throw new IOException("Photo could not be read");
                    return b;
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(bitmap -> {
                    if (binding == null) return;
                    binding.cropView.post(() -> {
                        if (binding == null) return;
                        binding.cropView.setPhoto(bitmap);
                        binding.btnCropUse.setEnabled(true);
                    });
                }, e -> {
                    AppLog.warn(TAG, "Photo not opened", e);
                    Toast.makeText(app, R.string.photo_failed, Toast.LENGTH_SHORT).show();
                    dismissAllowingStateLoss();
                }));
    }

    /** The circle is cut on the main thread (it reads the view); writing the file happens off it. */
    private void use() {
        Bitmap square = binding.cropView.crop(ProfilePhoto.SIZE);
        if (square == null) return;
        binding.btnCropUse.setEnabled(false);
        File out = croppedFile(requireContext());
        disposables.add(Single.fromCallable(() -> write(square, out))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(file -> {
                    if (!isAdded()) return;
                    Bundle result = new Bundle();
                    result.putString(KEY_FILE, file.getPath());
                    getParentFragmentManager().setFragmentResult(REQUEST, result);
                    dismiss();
                }, e -> {
                    AppLog.warn(TAG, "Cropped photo not written", e);
                    if (!isAdded()) return;
                    Toast.makeText(requireContext(), R.string.photo_failed, Toast.LENGTH_SHORT).show();
                    if (binding != null) binding.btnCropUse.setEnabled(true);
                }));
    }

    @WorkerThread
    private static File write(Bitmap square, File out) throws IOException {
        try (FileOutputStream stream = new FileOutputStream(out)) {
            square.compress(Bitmap.CompressFormat.JPEG, 92, stream);
        }
        return out;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }
}
