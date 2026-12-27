package com.vitalflow.app.data.fitness;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The Progress page's bars. Week: the last 7 days, one bar a day. Month: this calendar month, one bar
 * per week (Monday start) with the weekly goal as a line. Year: the last 12 months, one bar a month.
 * Totals (workouts, minutes, kg lifted) cover the period itself; {@code previousTotal} the one before.
 */
public record TrainingBars(List<LocalDate> starts, int[] counts, int current, int goal, int total, int previousTotal,
                           long minutes, double volumeKg) {

    public enum Period { WEEK, MONTH, YEAR }

    public static TrainingBars of(List<Workout> all, List<WorkoutSet> sets, Period period, int weekGoal,
                                  LocalDate today, ZoneId zone) {
        List<LocalDate> starts = new ArrayList<>();
        LocalDate from;
        LocalDate until; // exclusive
        LocalDate prevFrom;
        int goal = 0;
        switch (period) {
            case WEEK -> {
                from = today.minusDays(6);
                until = today.plusDays(1);
                prevFrom = from.minusDays(7);
                for (int i = 0; i < 7; i++) starts.add(from.plusDays(i));
            }
            case MONTH -> {
                YearMonth month = YearMonth.from(today);
                from = month.atDay(1);
                until = month.plusMonths(1).atDay(1);
                prevFrom = month.minusMonths(1).atDay(1);
                for (LocalDate wk = WeekGoal.weekStart(from); wk.isBefore(until); wk = wk.plusWeeks(1)) starts.add(wk);
                goal = weekGoal;
            }
            default -> {
                YearMonth last = YearMonth.from(today);
                from = last.minusMonths(11).atDay(1);
                until = last.plusMonths(1).atDay(1);
                prevFrom = last.minusMonths(23).atDay(1);
                for (int i = 0; i < 12; i++) starts.add(from.plusMonths(i));
            }
        }
        int[] counts = new int[starts.size()];
        int total = 0;
        int previous = 0;
        long minutes = 0;
        Set<String> inPeriod = new HashSet<>();
        for (Workout w : all) {
            if (w.isGoing()) continue;
            LocalDate d = Instant.ofEpochMilli(w.startedAt).atZone(zone).toLocalDate();
            int bar = barOf(starts, period, d);
            if (bar >= 0) counts[bar]++;
            if (!d.isBefore(from) && d.isBefore(until)) {
                total++;
                minutes += w.minutes();
                inPeriod.add(w.id);
            } else if (!d.isBefore(prevFrom) && d.isBefore(from)) {
                previous++;
            }
        }
        double volume = 0;
        for (WorkoutSet s : sets) if (s.counts() && inPeriod.contains(s.workoutId)) volume += s.volumeKg();
        return new TrainingBars(starts, counts, Math.max(0, barOf(starts, period, today)), goal, total, previous,
                minutes, volume);
    }

    private static int barOf(List<LocalDate> starts, Period period, LocalDate d) {
        for (int i = starts.size() - 1; i >= 0; i--) {
            LocalDate start = starts.get(i);
            LocalDate end = switch (period) {
                case WEEK -> start.plusDays(1);
                case MONTH -> start.plusWeeks(1);
                default -> start.plusMonths(1);
            };
            if (!d.isBefore(start) && d.isBefore(end)) return i;
        }
        return -1;
    }
}
