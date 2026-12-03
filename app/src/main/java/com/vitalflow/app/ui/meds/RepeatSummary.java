package com.vitalflow.app.ui.meds;

import android.content.Context;

import androidx.annotation.Nullable;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.MedSchedule;
import com.vitalflow.app.utils.Recurrence;

import java.time.LocalDate;

/** How a medication repeats, in words, for the Meds cards and rows. */
final class RepeatSummary {

    private RepeatSummary() {
    }

    /** "Every 2 weeks on Mon", "Monthly on day 15", "Mon, Tue"; null for every day. */
    @Nullable
    static String of(Context context, Medication med) {
        String days = med.getSelectedDays();
        boolean someDays = days != null && !days.isEmpty() && !MedSchedule.EVERY_DAY.equals(days);
        Recurrence rule = Recurrence.parse(med.getRepeatRule());
        if (rule == null) return someDays ? days.replace(",", ", ") : null;
        switch (rule.kind) {
            case EVERY_DAYS:
                return context.getResources().getQuantityString(R.plurals.repeat_summary_days, rule.value, rule.value);
            case EVERY_WEEKS:
                String on = someDays ? days.replace(",", ", ") : startWeekday(med);
                return context.getResources().getQuantityString(R.plurals.repeat_summary_weeks, rule.value, rule.value, on);
            default:
                return context.getString(R.string.repeat_summary_monthly, rule.value);
        }
    }

    private static String startWeekday(Medication med) {
        LocalDate start = DateKeys.parseDay(med.getStartDate());
        return start == null ? "" : DateKeys.weekday(start);
    }
}
