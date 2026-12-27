package com.vitalflow.app.data.fitness;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

/** A month's finished workouts (by the day they started) and their minutes, for the monthly recap. */
public record MonthTraining(int workouts, long minutes) {

    public boolean any() {
        return workouts > 0;
    }

    public static MonthTraining of(List<Workout> all, YearMonth month, ZoneId zone) {
        int count = 0;
        long minutes = 0;
        for (Workout w : all) {
            if (w.isGoing()) continue;
            if (!YearMonth.from(Instant.ofEpochMilli(w.startedAt).atZone(zone)).equals(month)) continue;
            count++;
            minutes += w.minutes();
        }
        return new MonthTraining(count, minutes);
    }
}
