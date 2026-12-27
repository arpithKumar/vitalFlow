package com.vitalflow.app.data.fitness;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The ticked sets of an exercise from the most recent workout that had it, to pre-fill the next one. */
public final class LastTime {

    private LastTime() {
    }

    public static List<WorkoutSet> of(String exerciseId, List<Workout> workouts, List<WorkoutSet> sets) {
        Map<String, Long> started = new HashMap<>();
        for (Workout w : workouts) started.put(w.id, w.startedAt);
        String latest = null;
        long latestAt = Long.MIN_VALUE;
        for (WorkoutSet s : sets) {
            if (!s.done || !exerciseId.equals(s.exerciseId)) continue;
            long at = started.getOrDefault(s.workoutId, Long.MIN_VALUE);
            if (at > latestAt) {
                latestAt = at;
                latest = s.workoutId;
            }
        }
        List<WorkoutSet> out = new ArrayList<>();
        if (latest == null) return out;
        for (WorkoutSet s : sets) {
            if (s.done && exerciseId.equals(s.exerciseId) && latest.equals(s.workoutId)) out.add(s);
        }
        out.sort(Comparator.comparingInt(s -> s.setIndex));
        return out;
    }
}
