package com.vitalflow.app.ui.period;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.vitalflow.app.utils.UiUtils;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.databinding.BottomSheetPeriodLogBinding;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;

/**
 * Logs flow and symptoms for one or more days. The days, and the entry already saved when one day
 * is edited, travel in the arguments so the sheet survives being recreated; it saves through the
 * Cycle screen that opened it.
 */
public class BottomSheetPeriodLog extends BottomSheetDialogFragment {

    private static final String ARG_KEYS = "date_keys";
    private static final String ARG_HAS_EXISTING = "has_existing";
    private static final String ARG_IS_FLOW = "is_flow";
    private static final String ARG_INTENSITY = "intensity";
    private static final String ARG_SYMPTOMS = "symptoms";

    private BottomSheetPeriodLogBinding binding;
    private List<String> dateKeys = new ArrayList<>();

    /** @param existing what is already logged, to show and edit (one day only); null for a new entry */
    static BottomSheetPeriodLog newInstance(List<String> keys, @Nullable PeriodLog existing) {
        Bundle args = new Bundle();
        args.putStringArrayList(ARG_KEYS, new ArrayList<>(keys));
        if (existing != null) {
            args.putBoolean(ARG_HAS_EXISTING, true);
            args.putBoolean(ARG_IS_FLOW, existing.isFlow);
            args.putInt(ARG_INTENSITY, existing.flowIntensity);
            args.putString(ARG_SYMPTOMS, existing.symptoms);
        }
        BottomSheetPeriodLog sheet = new BottomSheetPeriodLog();
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = BottomSheetPeriodLogBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(BottomSheetDialogFragment.STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
        List<String> keys = getArguments() != null ? getArguments().getStringArrayList(ARG_KEYS) : null;
        if (keys != null) dateKeys = keys;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        setupHeader();
        Bundle args = getArguments();
        if (args != null && args.getBoolean(ARG_HAS_EXISTING)) showExisting(args);
        else binding.chipGroupFlow.check(R.id.chipMedium);

        binding.btnSaveLog.setOnClickListener(v -> saveLog());
    }

    /** Selects the saved flow and symptoms, so editing a day starts from what is there. */
    private void showExisting(Bundle args) {
        if (!args.getBoolean(ARG_IS_FLOW)) {
            binding.chipGroupFlow.check(R.id.chipNone);
        } else {
            int intensity = args.getInt(ARG_INTENSITY);
            binding.chipGroupFlow.check(intensity <= 1 ? R.id.chipLight : intensity == 2 ? R.id.chipMedium : R.id.chipHeavy);
        }
        String symptoms = args.getString(ARG_SYMPTOMS);
        if (symptoms == null || symptoms.isEmpty() || symptoms.equals("None")) return;
        Set<String> saved = new HashSet<>();
        for (String s : symptoms.split(",")) saved.add(s.trim());
        for (ChipGroup group : new ChipGroup[]{binding.groupPhysical, binding.groupMood, binding.groupDigestive, binding.groupPCOS}) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child instanceof Chip && saved.contains(((Chip) child).getText().toString())) {
                    ((Chip) child).setChecked(true);
                }
            }
        }
    }

    private void setupHeader() {
        if (dateKeys.isEmpty()) return;

        if (dateKeys.size() == 1) {
            String prettyDate = formatDatePretty(dateKeys.get(0));
            binding.tvSheetTitle.setText("Log for " + prettyDate);
        } else {
            binding.tvSheetTitle.setText("Log for " + dateKeys.size() + " Days");
        }
    }

    private void saveLog() {

        StringBuilder symptomsBuilder = new StringBuilder();
        collectChips(binding.groupPhysical, symptomsBuilder);
        collectChips(binding.groupMood, symptomsBuilder);
        collectChips(binding.groupDigestive, symptomsBuilder);
        collectChips(binding.groupPCOS, symptomsBuilder);

        // 1. Get Flow
        int selectedFlowId = binding.chipGroupFlow.getCheckedChipId();

        // 2. Get Symptoms
        String symptoms = symptomsBuilder.toString();

        boolean hasSymptoms = symptomsBuilder.length() > 0;
        if (symptoms.isEmpty()) symptoms = "None";

        boolean isFlow;
        int intensity;

        if (selectedFlowId == View.NO_ID) {
            // CASE A: User selected NOTHING in the flow section.

            if (hasSymptoms) {
                // If they selected symptoms (e.g., Cramps) but NO flow,
                // assume it's just a symptom log (PMS).
                isFlow = false;
                intensity = 0;
            } else {
                // If they selected NOTHING (No symptoms, No flow chips),
                // assume they just want to mark the date as a PERIOD.
                // Default to Medium intensity.
                isFlow = true;
                intensity = 2;
            }
        } else if (selectedFlowId == R.id.chipNone) {
            // CASE B: User explicitly clicked "No Flow"
            isFlow = false;
            intensity = 0;
        } else {
            // CASE C: User selected a specific intensity
            isFlow = true;
            if (selectedFlowId == R.id.chipLight) intensity = 1;
            else if (selectedFlowId == R.id.chipMedium) intensity = 2;
            else intensity = 3; // Heavy
        }

        if (getParentFragment() instanceof PeriodFragment) {
            ((PeriodFragment) getParentFragment()).saveLogs(dateKeys, isFlow, intensity, symptoms);
        }
        dismiss();
    }

    private void collectChips(ChipGroup group, StringBuilder sb) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof Chip) {
                if (((Chip) child).isChecked()) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(((Chip) child).getText());
                }
            }
        }
    }

    private String formatDatePretty(String dateKey) {
        try {
            return new SimpleDateFormat("MMM dd", Locale.getDefault()).format(
                    new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(dateKey)
            );
        } catch (Exception e) {
            return dateKey;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}