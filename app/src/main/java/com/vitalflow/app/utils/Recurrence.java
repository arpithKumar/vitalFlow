package com.vitalflow.app.utils;

import androidx.annotation.Nullable;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

/**
 * How a medication repeats beyond "every day" and "on these days of the week" (which live in
 * {@code selectedDays}): every N days, every N weeks on chosen days, or monthly on a date. Stored in
 * {@code Medication.repeatRule} as "every_days:2", "every_weeks:2" or "monthly:15"; null means the
 * days of the week decide.
 */
public final class Recurrence {

    public enum Kind { EVERY_DAYS, EVERY_WEEKS, MONTHLY }

    public static final int MAX_INTERVAL = 99;
    private static final String EVERY_DAYS = "every_days";
    private static final String EVERY_WEEKS = "every_weeks";
    private static final String MONTHLY = "monthly";

    public final Kind kind;
    /** Every N days or weeks, or the day of the month (1-31). */
    public final int value;

    private Recurrence(Kind kind, int value) {
        this.kind = kind;
        this.value = value;
    }

    public static Recurrence everyDays(int n) {
        return new Recurrence(Kind.EVERY_DAYS, clamp(n, 1, MAX_INTERVAL));
    }

    public static Recurrence everyWeeks(int n) {
        return new Recurrence(Kind.EVERY_WEEKS, clamp(n, 1, MAX_INTERVAL));
    }

    public static Recurrence monthly(int dayOfMonth) {
        return new Recurrence(Kind.MONTHLY, clamp(dayOfMonth, 1, 31));
    }

    /** The stored rule, or null when there is none (or it cannot be read): then the days of the week apply. */
    @Nullable
    public static Recurrence parse(@Nullable String stored) {
        if (stored == null) return null;
        String[] parts = stored.trim().toLowerCase(Locale.ROOT).split(":");
        if (parts.length != 2) return null;
        int value;
        try {
            value = Integer.parseInt(parts[1].trim());
        } catch (NumberFormatException e) {
            return null;
        }
        switch (parts[0].trim()) {
            case EVERY_DAYS:
                return value >= 1 && value <= MAX_INTERVAL ? new Recurrence(Kind.EVERY_DAYS, value) : null;
            case EVERY_WEEKS:
                return value >= 1 && value <= MAX_INTERVAL ? new Recurrence(Kind.EVERY_WEEKS, value) : null;
            case MONTHLY:
                return value >= 1 && value <= 31 ? new Recurrence(Kind.MONTHLY, value) : null;
            default:
                return null;
        }
    }

    public String format() {
        switch (kind) {
            case EVERY_DAYS:
                return EVERY_DAYS + ":" + value;
            case EVERY_WEEKS:
                return EVERY_WEEKS + ":" + value;
            default:
                return MONTHLY + ":" + value;
        }
    }

    /**
     * Whether the medication is due on {@code day}.
     *
     * @param start    the start date, which every-N-days and every-N-weeks count from; if it cannot be
     *                 read, the medication is treated as due rather than hidden
     * @param weekdays the chosen days ("Mon,Thu") for every-N-weeks; none means the start date's weekday
     */
    public boolean isDue(LocalDate day, @Nullable LocalDate start, @Nullable String weekdays) {
        switch (kind) {
            case EVERY_DAYS:
                return start == null || Math.floorMod(ChronoUnit.DAYS.between(start, day), value) == 0;
            case EVERY_WEEKS:
                if (!onChosenDay(day, start, weekdays)) return false;
                if (start == null) return true;
                long weeks = ChronoUnit.WEEKS.between(weekStart(start), weekStart(day));
                return Math.floorMod(weeks, value) == 0;
            default:
                int target = Math.min(value, day.lengthOfMonth());
                return day.getDayOfMonth() == target;
        }
    }

    private static boolean onChosenDay(LocalDate day, @Nullable LocalDate start, @Nullable String weekdays) {
        boolean anyChosen = weekdays != null && !weekdays.isEmpty() && !MedSchedule.EVERY_DAY.equals(weekdays);
        if (!anyChosen) return start == null || day.getDayOfWeek() == start.getDayOfWeek();
        String today = DateKeys.weekday(day);
        for (String d : weekdays.split(",")) {
            if (d.trim().equals(today)) return true;
        }
        return false;
    }

    private static LocalDate weekStart(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
