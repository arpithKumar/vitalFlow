package com.vitalflow.app.data.fitness;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.people.Person;

/**
 * An exercise session read from Health Connect (a run, a ride…) as one of your workouts: id
 * "hc:<record id>", source "hc", read-only in the app. Activities are stored as English names.
 */
public final class HealthConnectWorkouts {

    private HealthConnectWorkouts() {
    }

    public static Workout of(String recordId, long startMs, long endMs, @Nullable String activity,
                             @Nullable String title, long changedAt) {
        String name = title != null && !title.trim().isEmpty() ? title.trim() : shortName(activity);
        Workout w = new Workout("hc:" + recordId, Person.YOU, name);
        w.source = Workout.SOURCE_HEALTH_CONNECT;
        w.activity = activity;
        w.startedAt = startMs;
        w.endedAt = Math.max(startMs, endMs);
        w.updatedAt = changedAt;
        return w;
    }

    /** "Running" → "Run"; the rest as they are. */
    static String shortName(@Nullable String activity) {
        if (activity == null || activity.isEmpty()) return "Workout";
        return switch (activity) {
            case "Running", "Running on a treadmill" -> "Run";
            case "Walking" -> "Walk";
            case "Biking", "Stationary biking" -> "Ride";
            case "Swimming" -> "Swim";
            case "Hiking" -> "Hike";
            default -> activity;
        };
    }
}
