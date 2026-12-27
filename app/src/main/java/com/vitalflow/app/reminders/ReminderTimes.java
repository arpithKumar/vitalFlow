package com.vitalflow.app.reminders;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * When the time-of-day reminders (water, health nudges, sleep, report, workout) next ring. Pure logic,
 * so it can be tested without Android; {@link ReminderAlarms} sets the alarms.
 */
public final class ReminderTimes {

    /** Water reminders stay quiet overnight. */
    public static final LocalTime QUIET_FROM = LocalTime.of(22, 0);
    public static final LocalTime QUIET_UNTIL = LocalTime.of(7, 0);

    private ReminderTimes() {
    }

    /**
     * The first time strictly after {@code now} at {@code minutesOfDay} on the clock. A time skipped by
     * a daylight-saving change rings just after the gap.
     */
    public static ZonedDateTime nextDaily(int minutesOfDay, ZonedDateTime now) {
        return Objects.requireNonNull(ReminderPlan.nextTrigger(minutesOfDay, now, day -> true));
    }

    /**
     * The water reminder after one at {@code after}: one interval later, on the whole minute (so a ring a
     * few milliseconds late never adds up), moved out of the quiet hours.
     */
    public static ZonedDateTime nextWater(int intervalMinutes, ZonedDateTime after) {
        ZonedDateTime next = after.truncatedTo(ChronoUnit.MINUTES).plusMinutes(intervalMinutes);
        if (!isQuiet(next.toLocalTime(), QUIET_FROM, QUIET_UNTIL)) return next;
        ZonedDateTime morning = next.with(QUIET_UNTIL);
        return morning.isAfter(next) ? morning : morning.plusDays(1).with(QUIET_UNTIL);
    }

    /**
     * After a restart, reboot or clock change: the water reminder already set ({@code setAtMillis}, 0 if
     * none) is kept while it is still ahead and no more than an interval away; otherwise the next
     * one is counted from now.
     */
    public static ZonedDateTime waterAfterRestart(long setAtMillis, int intervalMinutes, ZonedDateTime now) {
        ZonedDateTime fresh = nextWater(intervalMinutes, now);
        if (setAtMillis <= 0) return fresh;
        ZonedDateTime set = Instant.ofEpochMilli(setAtMillis).atZone(now.getZone());
        boolean ahead = set.isAfter(now);
        boolean tooFar = set.isAfter(now.plusMinutes(intervalMinutes)) && set.isAfter(fresh);
        return ahead && !tooFar ? set : fresh;
    }

    /** Whether {@code time} falls in [from, until); the window may run past midnight. */
    public static boolean isQuiet(LocalTime time, LocalTime from, LocalTime until) {
        if (from.equals(until)) return false;
        if (from.isBefore(until)) return !time.isBefore(from) && time.isBefore(until);
        return !time.isBefore(from) || time.isBefore(until);
    }
}
