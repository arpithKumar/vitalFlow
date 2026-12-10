package com.vitalflow.app.reminders;

import androidx.annotation.Nullable;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * When to remind the person to look at their report: weekly on Sunday (Monday catches up if the
 * phone's check ran late) and monthly on the 1st to 3rd (as the monthly recap). Each once per week
 * or month, by the key it was last sent for.
 */
public final class ReportReminders {

    public enum Kind { WEEKLY, MONTHLY }

    /** What the person picks in Settings (one popup, as the backup schedule). */
    public enum Choice {
        OFF(false, false), WEEKLY(true, false), MONTHLY(false, true), BOTH(true, true);

        public final boolean weekly, monthly;

        Choice(boolean weekly, boolean monthly) {
            this.weekly = weekly;
            this.monthly = monthly;
        }

        public static Choice of(boolean weekly, boolean monthly) {
            for (Choice c : values()) if (c.weekly == weekly && c.monthly == monthly) return c;
            return OFF;
        }
    }

    /** A reminder to send, and the key to remember it by (the week's Sunday, or the month). */
    public record Due(Kind kind, String key) {
    }

    private ReportReminders() {
    }

    public static List<Due> due(LocalDate today, @Nullable String lastWeek, @Nullable String lastMonth,
                                boolean weeklyOn, boolean monthlyOn) {
        List<Due> due = new ArrayList<>();
        if (weeklyOn) {
            DayOfWeek day = today.getDayOfWeek();
            LocalDate sunday = day == DayOfWeek.SUNDAY ? today : day == DayOfWeek.MONDAY ? today.minusDays(1) : null;
            if (sunday != null && !sunday.toString().equals(lastWeek)) due.add(new Due(Kind.WEEKLY, sunday.toString()));
        }
        if (monthlyOn && today.getDayOfMonth() <= 3) {
            String month = YearMonth.from(today).toString();
            if (!month.equals(lastMonth)) due.add(new Due(Kind.MONTHLY, month));
        }
        return due;
    }
}
