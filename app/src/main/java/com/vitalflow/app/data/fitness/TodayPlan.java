package com.vitalflow.app.data.fitness;

import androidx.annotation.Nullable;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * "Today" on the Fitness tab: what's done today (yours and Health Connect's, earliest first) and the
 * routine due by the rotation, until a routine workout is done today.
 */
public record TodayPlan(List<Workout> done, @Nullable Routine due) {

    public static TodayPlan of(List<Workout> all, List<Routine> routines, LocalDate today, ZoneId zone) {
        List<Workout> done = new ArrayList<>();
        boolean routineDone = false;
        for (Workout w : all) {
            if (w.isGoing()) continue;
            if (!Instant.ofEpochMilli(w.startedAt).atZone(zone).toLocalDate().equals(today)) continue;
            done.add(w);
            if (w.routineId != null) routineDone = true;
        }
        done.sort((a, b) -> Long.compare(a.startedAt, b.startedAt));
        Routine due = routineDone || routines.isEmpty() ? null : Rotation.next(routines, all);
        return new TodayPlan(done, due);
    }
}
