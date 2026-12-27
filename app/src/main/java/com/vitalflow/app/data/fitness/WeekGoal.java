package com.vitalflow.app.data.fitness;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

/** Workouts this week (Monday to Sunday; Health Connect ones count too) and weeks in a row at the goal. */
public final class WeekGoal {

    private WeekGoal() {
    }

    public static LocalDate weekStart(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public static int inWeek(List<Workout> all, LocalDate monday, ZoneId zone) {
        int n = 0;
        for (Workout w : all) {
            if (w.isGoing()) continue;
            LocalDate d = Instant.ofEpochMilli(w.startedAt).atZone(zone).toLocalDate();
            if (!d.isBefore(monday) && d.isBefore(monday.plusWeeks(1))) n++;
        }
        return n;
    }

    public static int thisWeek(List<Workout> all, LocalDate today, ZoneId zone) {
        return inWeek(all, weekStart(today), zone);
    }

    /** Weeks in a row that met the goal, ending last week; this week joins once it is met. */
    public static int weeksInARow(List<Workout> all, int goal, LocalDate today, ZoneId zone) {
        if (goal <= 0) return 0;
        LocalDate monday = weekStart(today);
        int n = inWeek(all, monday, zone) >= goal ? 1 : 0;
        for (LocalDate week = monday.minusWeeks(1); inWeek(all, week, zone) >= goal; week = week.minusWeeks(1)) n++;
        return n;
    }
}
