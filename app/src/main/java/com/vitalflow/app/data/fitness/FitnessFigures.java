package com.vitalflow.app.data.fitness;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Training in the last 30 days, for the report and PDF: workouts, minutes, work sets, weight lifted,
 * weeks in a row at the goal and exercises done heavier than ever (names as logged).
 */
public record FitnessFigures(int workouts, long minutes, int sets, double volumeKg, int weekGoal, int weeksAtGoal,
                             List<String> bests) {

    public boolean empty() {
        return workouts == 0;
    }

    public static FitnessFigures of(List<Workout> all, List<WorkoutSet> sets, int goal, LocalDate today, ZoneId zone) {
        long since = today.minusDays(29).atStartOfDay(zone).toInstant().toEpochMilli();
        Map<String, Workout> recent = new HashMap<>();
        Map<String, Long> started = new HashMap<>();
        int count = 0;
        long minutes = 0;
        for (Workout w : all) {
            if (w.isGoing()) continue;
            started.put(w.id, w.startedAt);
            if (w.startedAt < since) continue;
            recent.put(w.id, w);
            count++;
            minutes += w.minutes();
        }
        int setCount = 0;
        double volume = 0;
        Map<String, Double> before = new HashMap<>();
        Map<String, Double> during = new HashMap<>();
        Map<String, String> names = new HashMap<>();
        for (WorkoutSet s : sets) {
            if (!s.counts() || !started.containsKey(s.workoutId)) continue;
            if (recent.containsKey(s.workoutId)) {
                setCount++;
                volume += s.volumeKg();
                during.merge(s.exerciseId, s.weightKg, Math::max);
                names.putIfAbsent(s.exerciseId, s.exerciseName);
            } else {
                before.merge(s.exerciseId, s.weightKg, Math::max);
            }
        }
        Set<String> bests = new LinkedHashSet<>();
        for (Map.Entry<String, Double> e : during.entrySet()) {
            Double old = before.get(e.getKey());
            if (old != null && e.getValue() > old) bests.add(names.get(e.getKey()));
        }
        List<String> sorted = new ArrayList<>(bests);
        sorted.sort(String::compareTo);
        return new FitnessFigures(count, minutes, setCount, volume, goal, WeekGoal.weeksInARow(all, goal, today, zone), sorted);
    }
}
