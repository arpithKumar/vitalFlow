package com.vitalflow.app.reminders;

import androidx.annotation.Nullable;

import com.vitalflow.app.utils.DoseSchedule;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.function.Predicate;

/** When a dose's reminder should next ring. Pure logic, so it can be tested without Android. */
public final class ReminderPlan {

    /**
     * How far ahead to look for the next due day. A medication starting later than this gets its alarm
     * when the app next schedules reminders (every start, and after a reboot).
     */
    private static final int LOOK_AHEAD_DAYS = 400;

    private ReminderPlan() {
    }

    /**
     * The first time strictly after {@code now} at which this dose is due, or null if it never is
     * (the medication has ended). A time skipped by a daylight-saving change rings just after the gap.
     *
     * @param isDue whether the medication is taken on a given day (start/end dates, chosen weekdays)
     */
    @Nullable
    public static ZonedDateTime nextTrigger(int doseMinutes, ZonedDateTime now, Predicate<LocalDate> isDue) {
        LocalDate day = now.toLocalDate();
        for (int i = 0; i <= LOOK_AHEAD_DAYS; i++, day = day.plusDays(1)) {
            if (!isDue.test(day)) continue;
            ZonedDateTime at = ZonedDateTime.of(day, DoseSchedule.time(doseMinutes), now.getZone());
            if (at.isAfter(now)) return at;
        }
        return null;
    }

    /** Identifies one dose's alarm, the same on every run, so it can be replaced or cancelled. */
    public static int requestCode(String medId, int doseIndex) {
        return (medId + "#dose" + doseIndex).hashCode();
    }
}
