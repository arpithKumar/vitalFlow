package com.vitalflow.app.ui.meds;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.Nullable;

import com.google.android.material.chip.Chip;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.databinding.BottomSheetAddMedBinding;
import com.vitalflow.app.utils.MedSchedule;
import com.vitalflow.app.utils.Recurrence;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The "Repeat" part of the add / edit medication sheet: daily, on some weekdays, every N days,
 * every N weeks (on chosen weekdays) or monthly on a day. Made with the sheet so its numbers
 * survive a rotation; {@link #attach} / {@link #detach} follow the sheet's views.
 */
final class RepeatEditor {

    private static final String STATE_EVERY_DAYS = "every_days";
    private static final String STATE_EVERY_WEEKS = "every_weeks";
    private static final String STATE_MONTHLY_DAY = "monthly_day";
    private static final String[] WEEKDAYS = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};

    private int everyDays = 2;
    private int everyWeeks = 2;
    private int monthlyDay = LocalDate.now().getDayOfMonth();
    @Nullable private BottomSheetAddMedBinding binding;

    RepeatEditor(@Nullable Bundle state) {
        if (state == null) return;
        everyDays = state.getInt(STATE_EVERY_DAYS, everyDays);
        everyWeeks = state.getInt(STATE_EVERY_WEEKS, everyWeeks);
        monthlyDay = state.getInt(STATE_MONTHLY_DAY, monthlyDay);
    }

    void save(Bundle out) {
        out.putInt(STATE_EVERY_DAYS, everyDays);
        out.putInt(STATE_EVERY_WEEKS, everyWeeks);
        out.putInt(STATE_MONTHLY_DAY, monthlyDay);
    }

    void attach(BottomSheetAddMedBinding binding) {
        this.binding = binding;
        binding.chipGroupRepeat.setOnCheckedStateChangeListener((group, ids) -> show());
        binding.btnRepeatMinus.setOnClickListener(v -> step(-1));
        binding.btnRepeatPlus.setOnClickListener(v -> step(+1));
        show();
    }

    void detach() {
        binding = null;
    }

    /** Shows a saved medication's repeat (editing). */
    void fill(Medication med) {
        if (binding == null) return;
        String savedDays = med.getSelectedDays();
        boolean someDays = savedDays != null && !savedDays.isEmpty() && !savedDays.equals(MedSchedule.EVERY_DAY);
        Recurrence rule = Recurrence.parse(med.getRepeatRule());
        if (rule == null) {
            binding.chipGroupRepeat.check(someDays ? R.id.chipRepeatWeekdays : R.id.chipRepeatDaily);
        } else if (rule.kind == Recurrence.Kind.EVERY_DAYS) {
            everyDays = rule.value;
            binding.chipGroupRepeat.check(R.id.chipRepeatEveryDays);
        } else if (rule.kind == Recurrence.Kind.EVERY_WEEKS) {
            everyWeeks = rule.value;
            binding.chipGroupRepeat.check(R.id.chipRepeatEveryWeeks);
        } else {
            monthlyDay = rule.value;
            binding.chipGroupRepeat.check(R.id.chipRepeatMonthly);
        }
        if (someDays) {
            Chip[] chips = dayChips(binding);
            for (int i = 0; i < WEEKDAYS.length; i++) {
                if (savedDays.contains(WEEKDAYS[i])) chips[i].setChecked(true);
            }
        }
        show();
    }

    /** The weekdays to save ("Mon,Wed"), or every day when the repeat does not use weekdays or all are picked. */
    String selectedDays() {
        if (binding == null) return MedSchedule.EVERY_DAY;
        int repeat = binding.chipGroupRepeat.getCheckedChipId();
        boolean usesDays = repeat == R.id.chipRepeatWeekdays || repeat == R.id.chipRepeatEveryWeeks;
        List<String> days = new ArrayList<>();
        Chip[] chips = dayChips(binding);
        for (int i = 0; i < WEEKDAYS.length; i++) {
            if (chips[i].isChecked()) days.add(WEEKDAYS[i]);
        }
        return usesDays && !days.isEmpty() && days.size() < 7 ? TextUtils.join(",", days) : MedSchedule.EVERY_DAY;
    }

    /** The repeat rule to save, or null for daily / weekdays. */
    @Nullable
    String rule() {
        if (binding == null) return null;
        int repeat = binding.chipGroupRepeat.getCheckedChipId();
        Recurrence rule = repeat == R.id.chipRepeatEveryDays ? Recurrence.everyDays(everyDays)
                : repeat == R.id.chipRepeatEveryWeeks ? Recurrence.everyWeeks(everyWeeks)
                : repeat == R.id.chipRepeatMonthly ? Recurrence.monthly(monthlyDay)
                : null;
        return rule == null ? null : rule.format();
    }

    /** Shows the options of the chosen repeat: the weekday chips and/or the "every N" stepper. */
    private void show() {
        if (binding == null) return;
        int repeat = binding.chipGroupRepeat.getCheckedChipId();
        boolean weekdays = repeat == R.id.chipRepeatWeekdays;
        boolean days = repeat == R.id.chipRepeatEveryDays;
        boolean weeks = repeat == R.id.chipRepeatEveryWeeks;
        boolean monthly = repeat == R.id.chipRepeatMonthly;

        binding.scrollRepeatDays.setVisibility(weekdays || weeks ? View.VISIBLE : View.GONE);
        boolean stepper = days || weeks || monthly;
        binding.layoutRepeatInterval.setVisibility(stepper ? View.VISIBLE : View.GONE);
        binding.tvRepeatNote.setVisibility(stepper ? View.VISIBLE : View.GONE);
        if (!stepper) return;

        binding.tvRepeatPrefix.setText(monthly ? R.string.repeat_on_day : R.string.repeat_every);
        binding.tvRepeatValue.setText(String.valueOf(days ? everyDays : weeks ? everyWeeks : monthlyDay));
        if (days || weeks) binding.tvRepeatUnit.setText(days ? R.string.repeat_unit_days : R.string.repeat_unit_weeks);
        else binding.tvRepeatUnit.setText("");
        binding.tvRepeatNote.setText(days ? R.string.repeat_note_from_start
                : weeks ? R.string.repeat_note_weeks : R.string.repeat_note_monthly);
    }

    private void step(int delta) {
        if (binding == null) return;
        int repeat = binding.chipGroupRepeat.getCheckedChipId();
        if (repeat == R.id.chipRepeatEveryDays) {
            everyDays = Math.max(2, Math.min(Recurrence.MAX_INTERVAL, everyDays + delta));
        } else if (repeat == R.id.chipRepeatEveryWeeks) {
            everyWeeks = Math.max(1, Math.min(Recurrence.MAX_INTERVAL, everyWeeks + delta));
        } else if (repeat == R.id.chipRepeatMonthly) {
            monthlyDay = Math.floorMod(monthlyDay - 1 + delta, 31) + 1; // 31 + 1 wraps to 1
        }
        show();
    }

    private static Chip[] dayChips(BottomSheetAddMedBinding b) {
        return new Chip[]{b.chipMon, b.chipTue, b.chipWed, b.chipThu, b.chipFri, b.chipSat, b.chipSun};
    }
}
