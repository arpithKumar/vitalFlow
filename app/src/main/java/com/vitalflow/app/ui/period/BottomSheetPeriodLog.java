package com.vitalflow.app.ui.period;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.databinding.BottomSheetPeriodLogBinding;
import com.vitalflow.app.ui.lumen.ChoiceChips;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.UiUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Logs flow and symptoms for one or more days. The days, and the entry already saved when one day
 * is edited, travel in the arguments so the sheet survives being recreated; it saves through the
 * Cycle screen that opened it. Save stays off until a flow or a symptom is chosen.
 */
public class BottomSheetPeriodLog extends BottomSheetDialogFragment {

    private static final String ARG_KEYS = "date_keys";
    private static final String ARG_HAS_EXISTING = "has_existing";
    private static final String ARG_IS_FLOW = "is_flow";
    private static final String ARG_INTENSITY = "intensity";
    private static final String ARG_SYMPTOMS = "symptoms";
    private static final String ARG_PRESET_FLOW = "preset_flow";
    private static final String STATE_FLOW = "flow";
    private static final String STATE_SYMPTOMS = "chosen_symptoms";

    /** The chosen chip's wash by symptom group. */
    private static final Map<PeriodSymptom.Group, Integer> WASHES = new EnumMap<>(PeriodSymptom.Group.class);

    static {
        WASHES.put(PeriodSymptom.Group.BODY, R.color.lumen_wash_magenta);
        WASHES.put(PeriodSymptom.Group.MOOD, R.color.lumen_wash_violet);
        WASHES.put(PeriodSymptom.Group.DIGESTION, R.color.lumen_wash_amber);
        WASHES.put(PeriodSymptom.Group.SKIN, R.color.lumen_wash_blue);
    }

    private BottomSheetPeriodLogBinding binding;
    private List<String> dateKeys = new ArrayList<>();
    @Nullable private PeriodLog existing;
    private PeriodEntry.Flow flow = PeriodEntry.Flow.NOT_CHOSEN;
    /** Saved names of the chosen symptoms, in the order they were tapped. */
    private final Set<String> chosen = new LinkedHashSet<>();
    private final Map<PeriodEntry.Flow, MaterialCardView> tiles = new EnumMap<>(PeriodEntry.Flow.class);

    /** @param existing what is already logged, to show and edit (one day only); null for a new entry */
    static BottomSheetPeriodLog newInstance(List<String> keys, @Nullable PeriodLog existing) {
        return newInstance(keys, existing, PeriodEntry.Flow.NOT_CHOSEN);
    }

    /**
     * @param preset the flow chosen when the sheet opens on a new entry ("Log period" opens with a
     *               flow chosen, "Log symptoms" with none); ignored when editing a saved day
     */
    static BottomSheetPeriodLog newInstance(List<String> keys, @Nullable PeriodLog existing, PeriodEntry.Flow preset) {
        Bundle args = new Bundle();
        args.putString(ARG_PRESET_FLOW, preset.name());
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
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(BottomSheetDialogFragment.STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
        Bundle args = requireArguments();
        List<String> keys = args.getStringArrayList(ARG_KEYS);
        if (keys != null) dateKeys = keys;
        if (args.getBoolean(ARG_HAS_EXISTING) && dateKeys.size() == 1) {
            existing = new PeriodLog(dateKeys.get(0), args.getBoolean(ARG_IS_FLOW), args.getInt(ARG_INTENSITY),
                    args.getString(ARG_SYMPTOMS));
        }
        if (savedInstanceState != null) {
            flow = PeriodEntry.Flow.valueOf(savedInstanceState.getString(STATE_FLOW, PeriodEntry.Flow.NOT_CHOSEN.name()));
            List<String> saved = savedInstanceState.getStringArrayList(STATE_SYMPTOMS);
            if (saved != null) chosen.addAll(saved);
        } else {
            // Editing a day starts from what is saved; a new entry from the preset.
            flow = existing != null ? PeriodEntry.flowOf(existing)
                    : PeriodEntry.Flow.valueOf(args.getString(ARG_PRESET_FLOW, PeriodEntry.Flow.NOT_CHOSEN.name()));
            if (existing != null) chosen.addAll(PeriodEntry.symptomsOf(existing.symptoms));
        }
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
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        showTitle();
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());

        tiles.put(PeriodEntry.Flow.NONE, binding.tileFlowNone);
        tiles.put(PeriodEntry.Flow.LIGHT, binding.tileFlowLight);
        tiles.put(PeriodEntry.Flow.MEDIUM, binding.tileFlowMedium);
        tiles.put(PeriodEntry.Flow.HEAVY, binding.tileFlowHeavy);
        for (Map.Entry<PeriodEntry.Flow, MaterialCardView> tile : tiles.entrySet()) {
            // Tapping the chosen level again clears it.
            tile.getValue().setOnClickListener(v -> {
                flow = flow == tile.getKey() ? PeriodEntry.Flow.NOT_CHOSEN : tile.getKey();
                showChoices();
            });
        }
        addSymptomChips();

        binding.btnClearDay.setVisibility(existing != null ? View.VISIBLE : View.GONE);
        binding.btnClearDay.setOnClickListener(v -> {
            if (existing != null && getParentFragment() instanceof PeriodFragment) {
                ((PeriodFragment) getParentFragment()).clearDay(existing);
            }
            dismiss();
        });
        binding.btnSaveLog.setOnClickListener(v -> save());
        showChoices();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_FLOW, flow.name());
        outState.putStringArrayList(STATE_SYMPTOMS, new ArrayList<>(chosen));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        tiles.clear();
        binding = null;
    }

    /** "Log for Nov 24", or "Log for 3 days". */
    private void showTitle() {
        if (dateKeys.size() == 1) {
            LocalDate day = DateKeys.parseDay(dateKeys.get(0));
            String date = day != null ? day.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())) : dateKeys.get(0);
            binding.tvSheetTitle.setText(getString(R.string.log_title_day, date));
        } else {
            binding.tvSheetTitle.setText(getResources().getQuantityString(R.plurals.log_title_days, dateKeys.size(), dateKeys.size()));
        }
    }

    /** A label and a group of chips for each symptom group; each chip's tag is the saved name. */
    private void addSymptomChips() {
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        float dp = getResources().getDisplayMetrics().density;
        for (PeriodSymptom.Group group : PeriodSymptom.Group.values()) {
            TextView label = new TextView(requireContext());
            label.setText(group.label);
            label.setTextSize(13);
            label.setTextColor(ContextCompat.getColor(requireContext(), R.color.lumen_muted));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = Math.round(10 * dp);
            binding.symptomGroups.addView(label, params);

            ChipGroup chips = new ChipGroup(requireContext());
            chips.setChipSpacingHorizontal(Math.round(6 * dp));
            chips.setChipSpacingVertical(Math.round(2 * dp));
            for (PeriodSymptom symptom : PeriodSymptom.values()) {
                if (symptom.group != group) continue;
                Chip chip = (Chip) inflater.inflate(R.layout.item_symptom_chip, chips, false);
                chip.setText(symptom.label);
                chip.setTag(symptom.stored);
                chip.setChecked(chosen.contains(symptom.stored));
                ChoiceChips.tint(chip, wash(group));
                chip.setOnCheckedChangeListener((c, checked) -> {
                    if (checked) chosen.add(symptom.stored);
                    else chosen.remove(symptom.stored);
                    showChoices();
                });
                chips.addView(chip);
            }
            binding.symptomGroups.addView(chips);
        }
    }

    @ColorRes
    private static int wash(PeriodSymptom.Group group) {
        Integer wash = WASHES.get(group);
        return wash != null ? wash : R.color.lumen_wash_magenta;
    }

    /** Shows the chosen flow and the symptom count, and turns Save on once something is chosen. */
    private void showChoices() {
        if (binding == null) return;
        for (Map.Entry<PeriodEntry.Flow, MaterialCardView> tile : tiles.entrySet()) {
            boolean on = tile.getKey() == flow;
            MaterialCardView card = tile.getValue();
            card.setChecked(on);
            card.setCardBackgroundColor(on ? ContextCompat.getColor(requireContext(), R.color.lumen_wash_magenta)
                    : android.graphics.Color.TRANSPARENT);
            card.setStrokeWidth(on ? 0 : Math.round(getResources().getDisplayMetrics().density));
            TextView label = (TextView) card.getChildAt(0);
            TextViewCompat.setCompoundDrawableTintList(label, ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), on ? R.color.lumen_hue_magenta : R.color.lumen_muted)));
        }
        binding.tvChosen.setText(chosen.isEmpty() ? ""
                : getResources().getQuantityString(R.plurals.log_chosen, chosen.size(), chosen.size()));
        binding.btnSaveLog.setEnabled(PeriodEntry.canSave(flow, chosen));
    }

    private void save() {
        List<PeriodLog> logs = new ArrayList<>();
        // Symptoms in the sheet's order, so the same choice always saves the same text.
        List<String> symptoms = new ArrayList<>();
        for (PeriodSymptom s : PeriodSymptom.values()) {
            if (chosen.contains(s.stored)) symptoms.add(s.stored);
        }
        // Names this version doesn't know (from a newer version or an import) are kept.
        for (String name : chosen) {
            if (PeriodSymptom.of(name) == null) symptoms.add(name);
        }
        for (String key : dateKeys) {
            PeriodLog log = PeriodEntry.of(key, flow, symptoms);
            if (log != null) logs.add(log);
        }
        if (logs.isEmpty()) return;
        if (getParentFragment() instanceof PeriodFragment) ((PeriodFragment) getParentFragment()).saveLogs(logs);
        dismiss();
    }
}
