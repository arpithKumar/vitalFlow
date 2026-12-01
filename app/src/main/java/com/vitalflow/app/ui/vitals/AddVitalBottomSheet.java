package com.vitalflow.app.ui.vitals;

import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.databinding.LayoutAddVitalSheetBinding;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;

public class AddVitalBottomSheet extends BottomSheetDialogFragment {

    private LayoutAddVitalSheetBinding binding;
    private OnVitalAddedListener listener;

    public interface OnVitalAddedListener {
        void onVitalAdded(Vital vital);
    }

    public void setListener(OnVitalAddedListener listener) {
        this.listener = listener;
    }

    // --- 1. THEME & ANIMATION ---
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(BottomSheetDialogFragment.STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() != null && getDialog().getWindow() != null) {
            View bottomSheet = getDialog().findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = LayoutAddVitalSheetBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Chip Logic to toggle 2nd input field (BP needs diastolic)
        binding.chipGroupType.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) {
                int checkedId = checkedIds.get(0);
                if (checkedId == R.id.chipBP) {
                    binding.inputLayout2.setVisibility(View.VISIBLE);
                    binding.inputLayout1.setHint("Systolic");
                } else {
                    binding.inputLayout2.setVisibility(View.GONE);
                    binding.inputLayout1.setHint("Value");
                }
            }
        });

        binding.btnSaveVital.setOnClickListener(v -> saveVital());
    }

    private void saveVital() {
        String val1 = Objects.requireNonNull(binding.etValue1.getText()).toString();
        String val2 = Objects.requireNonNull(binding.etValue2.getText()).toString(); // Can be empty

        if (val1.isEmpty()) {
            Toast.makeText(getContext(), "Please enter a value", Toast.LENGTH_SHORT).show();
            return;
        }

        String type = "Heart Rate";
        String unit = "bpm";
        int idType = binding.chipGroupType.getCheckedChipId();

        if (idType == R.id.chipBP) {
            type = "Blood Pressure";
            unit = "mmHg";
            if (val2.isEmpty()) {
                Toast.makeText(getContext(), "Enter Diastolic Value", Toast.LENGTH_SHORT).show();
                return;
            }
        } else if (idType == R.id.chipOxygen) {
            type = "Oxygen (SpO2)";
            unit = "%";
        } else if (idType == R.id.chipWeight) {
            type = "Weight";
            unit = "kg";
        }

        StringBuilder ctx = new StringBuilder();
        for (int id : binding.chipGroupContext.getCheckedChipIds()) {
            Chip c = binding.getRoot().findViewById(id);
            if (c != null) ctx.append(c.getText()).append(", ");
        }

        StringBuilder symptoms = new StringBuilder();
        for (int id : binding.chipGroupSymptoms.getCheckedChipIds()) {
            Chip c = binding.getRoot().findViewById(id);
            if (c != null) symptoms.append(c.getText()).append(", ");
        }

        String date = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date());

        // Create Object
        Vital nv = new Vital(type, val1, val2.isEmpty() ? null : val2, unit, date, System.currentTimeMillis(), ctx.toString().trim(), symptoms.toString().trim());

        if (listener != null) listener.onVitalAdded(nv);
        binding.getRoot().performHapticFeedback(
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                        ? HapticFeedbackConstants.CONFIRM
                        : HapticFeedbackConstants.VIRTUAL_KEY);
        dismiss();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
