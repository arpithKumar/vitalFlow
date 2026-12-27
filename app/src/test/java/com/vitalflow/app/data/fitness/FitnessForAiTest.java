package com.vitalflow.app.data.fitness;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class FitnessForAiTest {

    private static final ZoneId UTC = ZoneId.of("UTC");

    private static Workout workout(String id, String date, String name, int minutes) {
        Workout w = new Workout(id, "", name);
        w.startedAt = LocalDate.parse(date).atTime(18, 0).atZone(UTC).toInstant().toEpochMilli();
        w.endedAt = w.startedAt + minutes * 60_000L;
        return w;
    }

    private static WorkoutSet set(String workoutId, String exercise, String name, int reps, double kg) {
        WorkoutSet s = new WorkoutSet(workoutId + exercise + reps + kg, workoutId, "", exercise, name);
        s.reps = reps;
        s.weightKg = kg;
        s.done = true;
        return s;
    }

    @Test
    public void text_givesTheWeekAgainstTheGoal_recentWorkouts_andBestsInKg() {
        LocalDate today = LocalDate.parse("2026-12-27");
        Workout legs = workout("a", "2026-12-25", "Legs", 52);
        Workout run = workout("b", "2026-12-23", "Run", 30);
        run.source = Workout.SOURCE_HEALTH_CONNECT;
        run.distanceM = 5200;
        List<WorkoutSet> sets = Arrays.asList(set("a", "b:squat", "Squat", 8, 72.5), set("a", "b:squat", "Squat", 8, 70));

        String text = FitnessForAi.text(Arrays.asList(legs, run), sets, 3, today, UTC);

        assertTrue(text, text.contains("Weekly goal: 3 workouts"));
        assertTrue(text, text.contains("This week so far: 2"));
        assertTrue(text, text.contains("Legs, 52 min, 2 sets"));
        assertTrue(text, text.contains("Run, 30 min, 5.2 km"));
        assertTrue(text, text.contains("Squat: best 72.5 kg x 8"));
        assertTrue(text, text.contains("Days since the last workout: 2"));
    }

    @Test
    public void text_withNothingLogged_saysSo() {
        String text = FitnessForAi.text(Collections.emptyList(), new ArrayList<>(), 3, LocalDate.parse("2026-12-27"), UTC);
        assertTrue(text, text.contains("No workouts logged yet"));
        assertFalse(text, text.contains("Days since"));
    }

    @Test
    public void workoutStillGoing_isLeftOut() {
        Workout going = workout("g", "2026-12-27", "Push", 0);
        going.endedAt = 0;
        String text = FitnessForAi.text(Collections.singletonList(going), new ArrayList<>(), 3,
                LocalDate.parse("2026-12-27"), UTC);
        assertTrue(text, text.contains("No workouts logged yet"));
    }
}
