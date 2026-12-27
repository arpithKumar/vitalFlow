package com.vitalflow.app.data.fitness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class WorkoutPlanTest {

    private static WorkoutSet done(Workout w, String ex, int pos, int idx, int reps, double kg) {
        WorkoutSet s = WorkoutSet.plan(w, ex, ex, pos, idx, reps, kg);
        s.done = true;
        return s;
    }

    @Test
    public void fromRoutine_prefillsFromLastTime_elseTheRoutineRepsAndNoWeight() {
        Workout last = Workout.start("", "Legs", "r", 1_000);
        last.endedAt = 2_000;
        List<WorkoutSet> history = Arrays.asList(done(last, "b:squat", 0, 0, 8, 70), done(last, "b:squat", 0, 1, 6, 72.5));
        Workout now = Workout.start("", "Legs", "r", 10_000);
        List<RoutineStep> steps = Arrays.asList(new RoutineStep("b:squat", "Squat", 3, 8, 120),
                new RoutineStep("b:lunge", "Walking lunges", 2, 12, 90));

        List<WorkoutSet> plan = WorkoutPlan.fromRoutine(now, steps, Collections.singletonList(last), history);

        assertEquals(5, plan.size());
        assertEquals(70.0, plan.get(0).weightKg, 0.001);
        assertEquals(8, plan.get(0).reps);
        assertEquals(72.5, plan.get(1).weightKg, 0.001);
        assertEquals(6, plan.get(1).reps);
        // A third set the last workout didn't have repeats its last set.
        assertEquals(72.5, plan.get(2).weightKg, 0.001);
        // Never done before: the routine's reps, no weight yet.
        assertEquals(12, plan.get(3).reps);
        assertEquals(0.0, plan.get(3).weightKg, 0.001);
        assertEquals(1, plan.get(3).position);
        for (WorkoutSet s : plan) {
            assertFalse(s.done);
            assertEquals(now.id, s.workoutId);
        }
    }

    @Test
    public void summary_countsTickedWorkSets_volume_andNewBests() {
        Workout w = Workout.start("", "Legs", "r", 0);
        w.endedAt = 52 * 60_000L;
        List<WorkoutSet> sets = new ArrayList<>(Arrays.asList(done(w, "b:squat", 0, 0, 8, 72.5), done(w, "b:squat", 0, 1, 8, 70)));
        WorkoutSet warm = done(w, "b:squat", 0, 2, 10, 40);
        warm.warmup = true;
        sets.add(warm);
        sets.add(WorkoutSet.plan(w, "b:squat", "Squat", 0, 3, 8, 72.5)); // not ticked

        WorkoutSummary s = WorkoutSummary.of(w, sets, java.util.Map.of("b:squat", 70.0));

        assertEquals(52, s.minutes());
        assertEquals(2, s.sets());
        assertEquals(8 * 72.5 + 8 * 70, s.volumeKg(), 0.001);
        assertEquals(Collections.singletonList("b:squat"), s.newBests());
    }

    @Test
    public void routineChanged_notWhenAPlannedExerciseWasOnlyLeftUnticked() {
        Workout w = Workout.start("", "Legs", "r", 0);
        List<RoutineStep> steps = Arrays.asList(new RoutineStep("b:squat", "Squat", 3, 8, 120),
                new RoutineStep("b:lunge", "Lunge", 3, 10, 90));
        // Stopped early: lunges still in the list, never ticked. The routine is unchanged.
        assertFalse(WorkoutPlan.routineChanged(steps, Arrays.asList(done(w, "b:squat", 0, 0, 8, 70),
                WorkoutSet.plan(w, "b:lunge", "Lunge", 1, 0, 10, 0))));
        // Lunges taken out of the workout: that is a change.
        assertTrue(WorkoutPlan.routineChanged(steps, Collections.singletonList(done(w, "b:squat", 0, 0, 8, 70))));
    }

    @Test
    public void routineChanged_whenExercisesDifferFromTheRoutine() {
        Workout w = Workout.start("", "Legs", "r", 0);
        List<RoutineStep> steps = Arrays.asList(new RoutineStep("b:squat", "Squat", 3, 8, 120));
        assertFalse(WorkoutPlan.routineChanged(steps, Collections.singletonList(done(w, "b:squat", 0, 0, 8, 70))));
        assertTrue(WorkoutPlan.routineChanged(steps, Arrays.asList(done(w, "b:squat", 0, 0, 8, 70),
                done(w, "b:calf_raise", 1, 0, 15, 40))));
        // Exercises only planned and never ticked don't count as a change.
        assertFalse(WorkoutPlan.routineChanged(steps, Arrays.asList(done(w, "b:squat", 0, 0, 8, 70),
                WorkoutSet.plan(w, "b:calf_raise", "Calf raise", 1, 0, 15, 40))));
    }

    @Test
    public void stepsFrom_aWorkout_keepsOrderAndSetsAndTheRoutineRest() {
        Workout w = Workout.start("", "Legs", "r", 0);
        List<RoutineStep> old = Arrays.asList(new RoutineStep("b:squat", "Squat", 3, 8, 120));
        List<WorkoutSet> sets = Arrays.asList(done(w, "b:squat", 0, 0, 8, 70), done(w, "b:squat", 0, 1, 8, 70),
                done(w, "b:calf_raise", 1, 0, 15, 40));
        List<RoutineStep> next = WorkoutPlan.stepsFrom(sets, old, 90);
        assertEquals(2, next.size());
        assertEquals(new RoutineStep("b:squat", "b:squat", 2, 8, 120), next.get(0));
        assertEquals(new RoutineStep("b:calf_raise", "b:calf_raise", 1, 15, 90), next.get(1));
    }
}
