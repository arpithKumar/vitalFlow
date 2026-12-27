package com.vitalflow.app.data.fitness;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The three rings on the Fitness tab, this week (Monday to Sunday): workouts against the goal, minutes
 * against 150 (the WHO's weekly activity guide), and work sets against last week's.
 */
public record WeekRings(int workouts, int goal, long minutes, long minutesGoal, int sets, int setsLastWeek) {

    public static final long MINUTES_GOAL = 150;

    public static WeekRings of(List<Workout> all, List<WorkoutSet> sets, int goal, LocalDate today, ZoneId zone) {
        LocalDate monday = WeekGoal.weekStart(today);
        Set<String> thisWeek = new HashSet<>();
        Set<String> lastWeek = new HashSet<>();
        int count = 0;
        long minutes = 0;
        for (Workout w : all) {
            if (w.isGoing()) continue;
            LocalDate d = Instant.ofEpochMilli(w.startedAt).atZone(zone).toLocalDate();
            if (!d.isBefore(monday) && d.isBefore(monday.plusWeeks(1))) {
                thisWeek.add(w.id);
                count++;
                minutes += w.minutes();
            } else if (!d.isBefore(monday.minusWeeks(1)) && d.isBefore(monday)) {
                lastWeek.add(w.id);
            }
        }
        int setsNow = 0;
        int setsBefore = 0;
        for (WorkoutSet s : sets) {
            if (!s.counts()) continue;
            if (thisWeek.contains(s.workoutId)) setsNow++;
            else if (lastWeek.contains(s.workoutId)) setsBefore++;
        }
        return new WeekRings(count, goal, minutes, MINUTES_GOAL, setsNow, setsBefore);
    }

    /** 0–1 for each ring. The sets ring is full once last week's count is matched (or any sets, after none). */
    public float workoutsShare() {
        return goal <= 0 ? 0 : Math.min(1f, workouts / (float) goal);
    }

    public float minutesShare() {
        return Math.min(1f, minutes / (float) minutesGoal);
    }

    public float setsShare() {
        if (setsLastWeek <= 0) return sets > 0 ? 1f : 0f;
        return Math.min(1f, sets / (float) setsLastWeek);
    }
}
