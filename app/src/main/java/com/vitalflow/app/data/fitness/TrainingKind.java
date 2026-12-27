package com.vitalflow.app.data.fitness;

import androidx.annotation.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** Strength, cardio or mobility: the routine chips and the drawn tile of a routine or workout. */
public enum TrainingKind {
    STRENGTH, CARDIO, MOBILITY;

    /** From an exercise's muscle group (stored English name); unknown counts as strength. */
    public static TrainingKind ofMuscle(@Nullable String muscle) {
        if ("Cardio".equals(muscle)) return CARDIO;
        if ("Mobility".equals(muscle)) return MOBILITY;
        return STRENGTH;
    }

    /** The kind with the most sets; a tie goes to strength, then cardio. */
    public static TrainingKind ofRoutine(List<RoutineStep> steps, Function<String, String> muscleOf) {
        int[] sets = new int[values().length];
        for (RoutineStep s : steps) sets[ofMuscle(muscleOf.apply(s.exerciseId())).ordinal()] += Math.max(1, s.sets());
        TrainingKind best = STRENGTH;
        for (TrainingKind k : values()) if (sets[k.ordinal()] > sets[best.ordinal()]) best = k;
        return best;
    }

    /** From a Health Connect activity name ({@code Workout.activity}, English). */
    public static TrainingKind ofActivity(@Nullable String activity) {
        if (activity == null) return STRENGTH;
        String a = activity.toLowerCase(Locale.ROOT);
        if (a.contains("yoga") || a.contains("pilates") || a.contains("stretch")) return MOBILITY;
        if (a.contains("weight") || a.contains("strength")) return STRENGTH;
        if (a.equals("workout")) return STRENGTH;
        return CARDIO; // running, walking, hiking, biking, swimming, rowing, elliptical, HIIT, dancing
    }
}
