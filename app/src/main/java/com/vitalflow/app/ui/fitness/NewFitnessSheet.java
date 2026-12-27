package com.vitalflow.app.ui.fitness;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.R;
import com.vitalflow.app.data.account.FocusAreas;
import com.vitalflow.app.data.account.FocusChoice;
import com.vitalflow.app.databinding.BottomSheetNewFitnessBinding;
import com.vitalflow.app.utils.UiUtils;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Offered once to people who chose their focus areas before Fitness existed (nothing chosen = all
 * on, so they already have it). Add Fitness turns it on; any other answer keeps the choice as it is.
 */
@AndroidEntryPoint
public class NewFitnessSheet extends BottomSheetDialogFragment {

    private static final String TAG = "NewFitness";
    private static final String[] OTHER_SHEETS = {"AppLockOffer", "ChooseFocus"};

    @Inject FocusAreas focus;
    @Nullable private BottomSheetNewFitnessBinding binding;

    public static void showIfDue(FragmentManager fragments, FocusAreas focus) {
        if (fragments.isStateSaved() || fragments.findFragmentByTag(TAG) != null || !focus.shouldOfferFitness()) return;
        for (String other : OTHER_SHEETS) if (fragments.findFragmentByTag(other) != null) return;
        new NewFitnessSheet().show(fragments, TAG);
    }

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        setStyle(BottomSheetDialogFragment.STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = BottomSheetNewFitnessBinding.inflate(inflater, container, false);
        binding.btnCloseSheet.setOnClickListener(v -> notNow());
        binding.btnNotNow.setOnClickListener(v -> notNow());
        binding.btnAddFitness.setOnClickListener(v -> {
            focus.save(focus.get().with(FocusChoice.FITNESS, true)); // also marks it answered
            dismiss();
        });
        return binding.getRoot();
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    private void notNow() {
        focus.fitnessAnswered();
        dismiss();
    }

    @Override
    public void onCancel(@NonNull DialogInterface dialog) {
        super.onCancel(dialog); // Back or a tap outside: an answer too
        focus.fitnessAnswered();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
