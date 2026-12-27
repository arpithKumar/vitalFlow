package com.vitalflow.app.data.fitness;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** An exercise's progress: the heaviest work set of each finished session, oldest first. */
public final class ProgressSeries {

    private ProgressSeries() {
    }

    /** {@code best}: heavier than every earlier session (the first session is not a best). */
    public record Point(long at, double kg, int reps, boolean best) {
    }

    /** @param sinceMs keep sessions from this time on (0 = all); bests still compare with everything before */
    public static List<Point> of(String exerciseId, List<Workout> workouts, List<WorkoutSet> sets, long sinceMs) {
        Map<String, Workout> byId = new HashMap<>();
        for (Workout w : workouts) if (!w.isGoing()) byId.put(w.id, w);
        Map<String, WorkoutSet> heaviest = new HashMap<>();
        for (WorkoutSet s : sets) {
            if (!exerciseId.equals(s.exerciseId) || !s.counts() || !byId.containsKey(s.workoutId)) continue;
            WorkoutSet cur = heaviest.get(s.workoutId);
            if (cur == null || s.weightKg > cur.weightKg || (s.weightKg == cur.weightKg && s.reps > cur.reps)) {
                heaviest.put(s.workoutId, s);
            }
        }
        List<WorkoutSet> ordered = new ArrayList<>(heaviest.values());
        ordered.sort((a, b) -> Long.compare(byId.get(a.workoutId).startedAt, byId.get(b.workoutId).startedAt));
        List<Point> points = new ArrayList<>();
        double top = -1;
        for (WorkoutSet s : ordered) {
            long at = byId.get(s.workoutId).startedAt;
            boolean best = top >= 0 && s.weightKg > top;
            top = Math.max(top, s.weightKg);
            if (at >= sinceMs) points.add(new Point(at, s.weightKg, s.reps, best));
        }
        return points;
    }
}
