package com.vitalflow.app.ui.lock;

import android.animation.ValueAnimator;
import android.app.Dialog;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;

import androidx.activity.ComponentDialog;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.vitalflow.app.R;
import com.vitalflow.app.databinding.DialogAppLockBinding;

/**
 * Full-screen cover shown while the app lock is closed. It is a dialog so that it also covers bottom
 * sheets and other dialogs that were open when the app was left. It holds no lock logic: the host
 * decides when it is shown and runs the unlock prompt.
 */
public class AppLockDialogFragment extends DialogFragment {

    private static final String TAG = "app_lock";

    private DialogAppLockBinding binding;

    /** Implemented by the activity that shows the cover. */
    public interface Host {
        void onUnlockRequested();

        /** A prompt opened or closed elsewhere (the confirmation in Settings). */
        void onLockStateChanged();
    }

    /** Shows or removes the cover. Call it from activity callbacks, not during a fragment transaction. */
    public static void sync(@NonNull FragmentManager fragmentManager, boolean locked) {
        Fragment current = fragmentManager.findFragmentByTag(TAG);
        if (locked) {
            if (current == null && !fragmentManager.isStateSaved()) {
                new AppLockDialogFragment().showNow(fragmentManager, TAG);
            }
        } else if (current instanceof DialogFragment) {
            ((DialogFragment) current).dismissAllowingStateLoss();
        }
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NO_FRAME, R.style.Theme_VitalFlow_AppLock);
        setCancelable(false);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        ComponentDialog dialog = (ComponentDialog) super.onCreateDialog(savedInstanceState);
        // Back leaves the app. It must never uncover it.
        dialog.getOnBackPressedDispatcher().addCallback(dialog, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                requireActivity().moveTaskToBack(true);
            }
        });
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = DialogAppLockBinding.inflate(inflater, container, false);
        binding.btnUnlock.setOnClickListener(v -> ((Host) requireActivity()).onUnlockRequested());
        // The waves run to the screen edges; the content stays clear of the system bars and cutouts.
        // Both sides get the same padding, so a cutout on one side does not push it off centre.
        ViewCompat.setOnApplyWindowInsetsListener(binding.lockContent, (content, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            int side = Math.max(bars.left, bars.right);
            content.setPadding(side, bars.top, side, bars.bottom);
            return insets;
        });
        return binding.getRoot();
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        Window window = dialog != null ? dialog.getWindow() : null;
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
        setWavesMoving(true);
    }

    @Override
    public void onStop() {
        setWavesMoving(false);
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }

    /** Runs the waves while the cover can be seen, unless the phone is set to remove animations. */
    private void setWavesMoving(boolean visible) {
        if (binding == null) {
            return;
        }
        boolean move = visible && ValueAnimator.areAnimatorsEnabled();
        for (ImageView image : new ImageView[]{binding.imgLockOrb, binding.imgLockWaves}) {
            Drawable drawable = image.getDrawable();
            if (drawable instanceof Animatable) {
                if (move) {
                    ((Animatable) drawable).start();
                } else {
                    ((Animatable) drawable).stop();
                }
            }
        }
    }
}
