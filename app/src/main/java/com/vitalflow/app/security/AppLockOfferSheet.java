package com.vitalflow.app.security;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.R;
import com.vitalflow.app.databinding.BottomSheetAppLockOfferBinding;
import com.vitalflow.app.ui.profile.ProfileFragment;

/**
 * "Lock VitalFlow?": offered once on Home after a sign-in ({@link AppLockOffer}). Turning it on
 * goes through the same confirmation as the Settings switch; any other way out is "not now".
 */
public class AppLockOfferSheet extends BottomSheetDialogFragment {

    private static final String TAG = "AppLockOffer";
    /** Permission questions on first launch come first; the offer waits for the next visit. */
    private static final String PERMISSION_SHEET = "PermissionSheet";

    private BottomSheetAppLockOfferBinding binding;

    /** Shows the offer when it is due and nothing else is being asked. */
    public static void showIfDue(FragmentManager fragments, android.content.Context context) {
        if (fragments.isStateSaved() || fragments.findFragmentByTag(TAG) != null
                || fragments.findFragmentByTag(PERMISSION_SHEET) != null) return;
        if (!AppLockOffer.shouldOffer(context)) return;
        new AppLockOfferSheet().show(fragments, TAG);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(BottomSheetDialogFragment.STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = BottomSheetAppLockOfferBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // Offered now: not again until the next sign-in, whatever the answer.
        AppLockOffer.done(requireContext());
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        binding.btnNotNow.setOnClickListener(v -> dismiss());
        binding.btnTurnOn.setOnClickListener(v -> {
            if (requireActivity() instanceof ProfileFragment.Host host) host.onAppLockSwitchRequested(true);
            dismiss();
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
