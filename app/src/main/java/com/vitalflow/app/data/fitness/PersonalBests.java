package com.vitalflow.app.data.fitness;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Heaviest ticked, non-warm-up set per exercise, and which exercises beat it today. */
public final class PersonalBests {

    private PersonalBests() {
    }

    public static Map<String, Double> heaviest(List<WorkoutSet> sets) {
        Map<String, Double> best = new HashMap<>();
        for (WorkoutSet s : sets) {
            if (!s.counts()) continue;
            best.merge(s.exerciseId, s.weightKg, Math::max);
        }
        return best;
    }

    /** Exercises done heavier than ever before; an exercise done for the first time isn't a "new best". */
    public static Set<String> newBests(List<WorkoutSet> today, Map<String, Double> before) {
        Set<String> fresh = new HashSet<>();
        for (Map.Entry<String, Double> e : heaviest(today).entrySet()) {
            Double old = before.get(e.getKey());
            if (old != null && old > 0 && e.getValue() > old) fresh.add(e.getKey());
        }
        return fresh;
    }
}
