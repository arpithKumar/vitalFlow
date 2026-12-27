package com.vitalflow.app.data.fitness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

public class MonthTrainingTest {

    private static final ZoneId ZONE = ZoneId.of("UTC");

    private static Workout w(LocalDateTime start, int minutes, boolean going) {
        Workout w = new Workout(start.toString(), "", "Legs");
        w.startedAt = start.atZone(ZONE).toInstant().toEpochMilli();
        w.endedAt = going ? 0 : w.startedAt + minutes * 60_000L;
        return w;
    }

    @Test
    public void countsFinishedWorkoutsStartedThatMonth() {
        List<Workout> all = List.of(
                w(LocalDateTime.of(2026, 11, 30, 23, 30), 60, false),
                w(LocalDateTime.of(2026, 12, 1, 7, 0), 40, false),
                w(LocalDateTime.of(2026, 12, 15, 18, 0), 50, false),
                w(LocalDateTime.of(2026, 12, 31, 18, 0), 30, true),
                w(LocalDateTime.of(2027, 1, 1, 0, 10), 30, false));
        MonthTraining m = MonthTraining.of(all, YearMonth.of(2026, 12), ZONE);
        assertEquals(2, m.workouts());
        assertEquals(90, m.minutes());
    }

    @Test
    public void noWorkouts_isNothing() {
        assertFalse(MonthTraining.of(List.of(), YearMonth.of(2026, 12), ZONE).any());
    }
}
