package com.vitalflow.app.data.fitness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

public class FitnessFiguresTest {

    private static final ZoneId ZONE = ZoneId.of("UTC");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 27);

    private static Workout w(String id, LocalDate day, int minutes) {
        Workout w = new Workout(id, "", "Legs");
        w.startedAt = day.atTime(9, 0).atZone(ZONE).toInstant().toEpochMilli();
        w.endedAt = w.startedAt + minutes * 60_000L;
        return w;
    }

    private static WorkoutSet s(String workout, String exercise, double kg, int reps) {
        WorkoutSet s = new WorkoutSet();
        s.id = workout + exercise + kg;
        s.workoutId = workout;
        s.exerciseId = exercise;
        s.exerciseName = exercise;
        s.weightKg = kg;
        s.reps = reps;
        s.done = true;
        return s;
    }

    @Test
    public void last30Days_countsWorkoutsMinutesSetsAndWeight() {
        List<Workout> ws = List.of(w("old", TODAY.minusDays(40), 50), w("a", TODAY.minusDays(3), 45), w("b", TODAY, 30));
        List<WorkoutSet> sets = List.of(s("old", "Squat", 100, 5), s("a", "Squat", 80, 5), s("a", "Squat", 80, 5),
                s("b", "Bench", 50, 10));
        FitnessFigures f = FitnessFigures.of(ws, sets, 3, TODAY, ZONE);
        assertEquals(2, f.workouts());
        assertEquals(75, f.minutes());
        assertEquals(3, f.sets());
        assertEquals(80 * 5 * 2 + 50 * 10, f.volumeKg(), 0.01);
        assertEquals(3, f.weekGoal());
    }

    @Test
    public void bests_areExercisesHeavierThanEverBefore_inTheLast30Days() {
        List<Workout> ws = List.of(w("old", TODAY.minusDays(40), 50), w("a", TODAY.minusDays(3), 45));
        List<WorkoutSet> sets = List.of(s("old", "Squat", 70, 5), s("a", "Squat", 75, 5),
                s("old", "Row", 60, 8), s("a", "Row", 55, 8));
        assertEquals(List.of("Squat"), FitnessFigures.of(ws, sets, 3, TODAY, ZONE).bests());
    }

    @Test
    public void nothingLogged_isEmpty() {
        assertTrue(FitnessFigures.of(List.of(), List.of(), 3, TODAY, ZONE).empty());
    }
}
