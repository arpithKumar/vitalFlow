package com.vitalflow.app.data.fitness;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** "Workout done": time, work sets ticked, weight lifted and exercises done heavier than ever. */
public record WorkoutSummary(long minutes, int sets, double volumeKg, List<String> newBests) {

    /** @param bestsBefore heaviest set per exercise before this workout */
    public static WorkoutSummary of(Workout workout, List<WorkoutSet> sets, Map<String, Double> bestsBefore) {
        int count = 0;
        double volume = 0;
        for (WorkoutSet s : sets) {
            if (!s.counts()) continue;
            count++;
            volume += s.volumeKg();
        }
        List<String> fresh = new ArrayList<>(PersonalBests.newBests(sets, bestsBefore));
        java.util.Collections.sort(fresh);
        return new WorkoutSummary(workout.minutes(), count, volume, fresh);
    }
}
