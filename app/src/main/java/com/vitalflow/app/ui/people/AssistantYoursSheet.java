package com.vitalflow.app.ui.people;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.R;
import com.vitalflow.app.data.people.CurrentPerson;
import com.vitalflow.app.databinding.BottomSheetAssistantYoursBinding;
import com.vitalflow.app.utils.UiUtils;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * The AI orb (or a spoken question) while someone else is shown: the assistant only helps with your
 * own health, so nothing about them is sent. "Switch to you" shows you again. Closes by ✕, Back, a
 * swipe down or a tap outside.
 */
@AndroidEntryPoint
public class AssistantYoursSheet extends BottomSheetDialogFragment {

    public static final String TAG = "AssistantYours";
    private static final String ARG_NAME = "name";

    @Inject CurrentPerson current;

    public static void showFor(FragmentManager fm, String firstName) {
        if (fm.isStateSaved() || fm.findFragmentByTag(TAG) != null) return;
        AssistantYoursSheet sheet = new AssistantYoursSheet();
        Bundle args = new Bundle();
        args.putString(ARG_NAME, firstName);
        sheet.setArguments(args);
        sheet.show(fm, TAG);
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        BottomSheetAssistantYoursBinding b = BottomSheetAssistantYoursBinding.inflate(inflater, container, false);
        String name = requireArguments().getString(ARG_NAME, "");
        b.tvSheetTitle.setText(getString(R.string.assistant_yours_title, name));
        b.tvAssistantBody.setText(getString(R.string.assistant_yours_body, name));
        b.btnSwitchToYou.setOnClickListener(v -> {
            current.set(null);
            dismiss();
        });
        b.btnLater.setOnClickListener(v -> dismiss());
        b.btnCloseSheet.setOnClickListener(v -> dismiss());
        return b.getRoot();
    }
}
