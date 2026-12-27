package com.vitalflow.app.data.fitness;

/** Estimated one-rep max (Epley); not estimated above 12 reps, where it stops being useful. */
public final class OneRepMax {

    private OneRepMax() {
    }

    public static double estimate(double weightKg, int reps) {
        if (reps <= 0 || reps > 12 || weightKg <= 0) return 0;
        if (reps == 1) return weightKg;
        return weightKg * (1 + reps / 30.0);
    }
}
