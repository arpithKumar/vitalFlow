package com.vitalflow.app.ui.vitals;

import com.vitalflow.app.ui.lumen.ChoiceChips;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.databinding.LayoutAddVitalSheetBinding;
import com.vitalflow.app.utils.UiUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** New reading: type, value (checked before saving), context and symptoms. */
public class AddVitalBottomSheet extends BottomSheetDialogFragment {

    private LayoutAddVitalSheetBinding binding;
    private OnVitalAddedListener listener;

    public interface OnVitalAddedListener {
        void onVitalAdded(Vital vital);
    }

    public void setListener(OnVitalAddedListener listener) {
        this.listener = listener;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(BottomSheetDialogFragment.STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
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
        ChoiceChips.tint(binding.chipHeartRate, VitalType.HEART_RATE.wash);
        ChoiceChips.tint(binding.chipBP, VitalType.BLOOD_PRESSURE.wash);
        ChoiceChips.tint(binding.chipOxygen, VitalType.SPO2.wash);
        ChoiceChips.tint(binding.chipWeight, VitalType.WEIGHT.wash);
        for (ChipGroup group : new ChipGroup[]{binding.chipGroupContext, binding.chipGroupSymptoms}) {
            for (int i = 0; i < group.getChildCount(); i++) {
                ChoiceChips.tint((Chip) group.getChildAt(i), R.color.lumen_wash_amber);
            }
        }
        binding.chipGroupType.setOnCheckedStateChangeListener((group, ids) -> showType());
        // Logging these is fine, but if they are happening now the person may need help first.
        binding.chipGroupSymptoms.setOnCheckedStateChangeListener((group, ids) -> {
            boolean urgent = binding.chipShortOfBreath.isChecked() || binding.chipChestDiscomfort.isChecked();
            boolean appeared = urgent && binding.tvUrgentNote.getVisibility() != View.VISIBLE;
            binding.tvUrgentNote.setVisibility(urgent ? View.VISIBLE : View.GONE);
            // It sits below the symptoms; on a short screen that's out of view, so bring it up.
            if (appeared) {
                binding.tvUrgentNote.post(() -> {
                    if (binding == null) return;
                    int bottom = binding.tvUrgentNote.getBottom() - binding.scrollContainer.getHeight();
                    if (bottom > binding.scrollContainer.getScrollY()) binding.scrollContainer.smoothScrollTo(0, bottom);
                });
            }
        });
        showType();
        binding.btnSaveVital.setOnClickListener(v -> saveVital());
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
    }

    private VitalType type() {
        int id = binding.chipGroupType.getCheckedChipId();
        if (id == R.id.chipBP) return VitalType.BLOOD_PRESSURE;
        if (id == R.id.chipOxygen) return VitalType.SPO2;
        if (id == R.id.chipWeight) return VitalType.WEIGHT;
        return VitalType.HEART_RATE;
    }

    /** Blood pressure shows the lower number too; weight allows a decimal point. */
    private void showType() {
        VitalType t = type();
        boolean bp = t == VitalType.BLOOD_PRESSURE;
        // Blood pressure: the two numbers share the row equally (labels wrap rather than being
        // cut on narrow phones or with large text); one number keeps its natural width.
        for (View column : new View[]{binding.groupValue1, binding.groupValue2}) {
            android.widget.LinearLayout.LayoutParams lp = (android.widget.LinearLayout.LayoutParams) column.getLayoutParams();
            lp.width = bp ? 0 : ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.weight = bp ? 1 : 0;
            column.setLayoutParams(lp);
        }
        binding.tvSlash.setVisibility(bp ? View.VISIBLE : View.GONE);
        binding.groupValue2.setVisibility(bp ? View.VISIBLE : View.GONE);
        binding.tvLabel1.setVisibility(bp ? View.VISIBLE : View.GONE);
        // The fields show the chosen type's icon, in its colour.
        for (android.widget.EditText field : new android.widget.EditText[]{binding.etValue1, binding.etValue2}) {
            field.setCompoundDrawablesRelativeWithIntrinsicBounds(t.icon, 0, 0, 0);
            field.setCompoundDrawablePadding(Math.round(8 * getResources().getDisplayMetrics().density));
            androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(field,
                    android.content.res.ColorStateList.valueOf(androidx.core.content.ContextCompat.getColor(requireContext(), t.hue)));
        }
        // A number typed for another type would not mean the same here.
        binding.etValue1.setText("");
        binding.etValue2.setText("");
        // A sample reading as the hint ("72"); the field's name is spoken by screen readers.
        binding.etValue1.setHint(switch (t) {
            case HEART_RATE -> R.string.vitals_example_hr;
            case BLOOD_PRESSURE -> R.string.vitals_example_systolic;
            case SPO2 -> R.string.vitals_example_spo2;
            case WEIGHT -> R.string.vitals_example_weight;
        });
        binding.etValue1.setContentDescription(getString(bp ? R.string.vitals_systolic : R.string.vitals_value));
        binding.etValue2.setHint(R.string.vitals_example_diastolic);
        binding.etValue2.setContentDescription(getString(R.string.vitals_diastolic));
        binding.etValue1.setInputType(t == VitalType.WEIGHT
                ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL : InputType.TYPE_CLASS_NUMBER);
        binding.tvUnit.setText(t.unit);
        binding.tvValueError.setVisibility(View.GONE);
    }

    private void saveVital() {
        VitalType t = type();
        VitalInput.Result r = VitalInput.check(t, binding.etValue1.getText(),
                t == VitalType.BLOOD_PRESSURE ? binding.etValue2.getText() : null);
        if (r.error() != VitalInput.Error.NONE) {
            showError(t, r.error());
            return;
        }
        String date = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date());
        Vital vital = new Vital(t.stored, r.value1(), r.value2(), t.unit, date, System.currentTimeMillis(),
                tags(binding.chipGroupContext), tags(binding.chipGroupSymptoms));
        if (listener != null) listener.onVitalAdded(vital);
        binding.getRoot().performHapticFeedback(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY);
        dismiss();
    }

    private void showError(VitalType t, VitalInput.Error error) {
        @StringRes int message;
        EditText field = binding.etValue1;
        switch (error) {
            case EMPTY -> message = R.string.vitals_err_empty;
            case NOT_A_NUMBER -> message = t == VitalType.SPO2 ? R.string.vitals_err_range_spo2 : R.string.vitals_err_number;
            case DIASTOLIC_MISSING -> {
                message = R.string.vitals_err_diastolic_missing;
                field = binding.etValue2;
            }
            case DIASTOLIC_OUT_OF_RANGE -> {
                message = R.string.vitals_err_range_diastolic;
                field = binding.etValue2;
            }
            case DIASTOLIC_NOT_LOWER -> {
                message = R.string.vitals_err_diastolic_not_lower;
                field = binding.etValue2;
            }
            default -> message = switch (t) {
                case HEART_RATE -> R.string.vitals_err_range_hr;
                case BLOOD_PRESSURE -> R.string.vitals_err_range_systolic;
                case SPO2 -> R.string.vitals_err_range_spo2;
                case WEIGHT -> R.string.vitals_err_range_weight;
            };
        }
        binding.tvValueError.setText(message);
        binding.tvValueError.setVisibility(View.VISIBLE);
        field.requestFocus();
    }

    /** The chosen chips' saved values ("Missed Meds, Stressed"), as earlier versions saved them. */
    private static String tags(ChipGroup group) {
        List<String> out = new ArrayList<>();
        for (int id : group.getCheckedChipIds()) {
            View chip = group.findViewById(id);
            if (chip != null && chip.getTag() != null) out.add(chip.getTag().toString());
        }
        return String.join(", ", out);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
