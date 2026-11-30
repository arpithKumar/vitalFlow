package com.vitalflow.app.ui.lock;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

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

    /** Implemented by the activity that shows the cover. */
    public interface Host {
        void onUnlockRequested();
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
        DialogAppLockBinding binding = DialogAppLockBinding.inflate(inflater, container, false);
        binding.btnUnlock.setOnClickListener(v -> ((Host) requireActivity()).onUnlockRequested());
        // The waves run to the screen edges; the content stays clear of the system bars and cutouts.
        ViewCompat.setOnApplyWindowInsetsListener(binding.lockContent, (content, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            content.setPadding(bars.left, bars.top, bars.right, bars.bottom);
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
    }
}
