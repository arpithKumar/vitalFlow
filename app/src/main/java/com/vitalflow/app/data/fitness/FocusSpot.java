package com.vitalflow.app.data.fitness;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where you are in the focus view: the first set not done yet (exercises in order, then sets), which
 * exercise that is, and what comes after it. With every set done it stays on the last exercise.
 * {@link #at} is the same for an exercise picked with previous / next.
 */
public record FocusSpot(int exercise, int exercises, @Nullable WorkoutSet current, int setNumber, int setsInExercise,
                        @Nullable String nextExerciseName) {

    public static FocusSpot of(List<WorkoutSet> sets) {
        List<List<WorkoutSet>> groups = groups(sets);
        for (int i = 0; i < groups.size(); i++) {
            for (WorkoutSet s : groups.get(i)) if (!s.done) return spot(groups, i);
        }
        return spot(groups, groups.size() - 1);
    }

    /** The exercise at {@code index} (clamped). */
    public static FocusSpot at(List<WorkoutSet> sets, int index) {
        List<List<WorkoutSet>> groups = groups(sets);
        return spot(groups, Math.max(0, Math.min(groups.size() - 1, index)));
    }

    private static FocusSpot spot(List<List<WorkoutSet>> groups, int i) {
        if (groups.isEmpty()) return new FocusSpot(0, 0, null, 0, 0, null);
        List<WorkoutSet> g = groups.get(i);
        String next = i + 1 < groups.size() ? groups.get(i + 1).get(0).exerciseName : null;
        for (int j = 0; j < g.size(); j++) {
            if (!g.get(j).done) return new FocusSpot(i, groups.size(), g.get(j), j + 1, g.size(), next);
        }
        return new FocusSpot(i, groups.size(), null, g.size(), g.size(), next);
    }

    /** Sets grouped by exercise, exercises and sets in order. */
    public static List<List<WorkoutSet>> groups(List<WorkoutSet> sets) {
        List<WorkoutSet> ordered = new ArrayList<>(sets);
        ordered.sort((a, b) -> a.position != b.position ? Integer.compare(a.position, b.position)
                : Integer.compare(a.setIndex, b.setIndex));
        Map<Integer, List<WorkoutSet>> byExercise = new LinkedHashMap<>();
        for (WorkoutSet s : ordered) byExercise.computeIfAbsent(s.position, k -> new ArrayList<>()).add(s);
        return new ArrayList<>(byExercise.values());
    }
}
