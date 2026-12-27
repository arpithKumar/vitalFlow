package com.vitalflow.app.data.fitness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class FitnessRulesTest {

    private static final ZoneId UTC = ZoneId.of("UTC");

    private static long at(String date) {
        return LocalDate.parse(date).atTime(18, 0).atZone(UTC).toInstant().toEpochMilli();
    }

    private static Workout workout(String id, String date, String routineId) {
        Workout w = new Workout(id, "", "W");
        w.routineId = routineId;
        w.startedAt = at(date);
        w.endedAt = w.startedAt + 45 * 60_000L;
        return w;
    }

    private static WorkoutSet set(String workoutId, String exercise, int reps, double kg, boolean done, boolean warmup) {
        WorkoutSet s = new WorkoutSet(workoutId + exercise + reps + kg, workoutId, "", exercise, exercise);
        s.reps = reps;
        s.weightKg = kg;
        s.done = done;
        s.warmup = warmup;
        return s;
    }

    @Test
    public void routineSteps_roundTrip_andSkipBrokenParts() {
        List<RoutineStep> steps = Arrays.asList(new RoutineStep("b:squat", "Squat", 3, 8, 120),
                new RoutineStep("c:1", "Hip thrust", 4, 10, 90));
        String text = RoutineStep.encode(steps);
        assertEquals(steps, RoutineStep.decode(text));
        assertTrue(RoutineStep.decode("").isEmpty());
        assertTrue(RoutineStep.decode("not json").isEmpty());
    }

    @Test
    public void bests_ignoreWarmupsAndUnticked_andSpotNewOnes() {
        List<WorkoutSet> before = Arrays.asList(set("a", "b:squat", 8, 70, true, false),
                set("a", "b:squat", 5, 90, true, true),          // warm-up: never a best
                set("a", "b:squat", 3, 95, false, false));        // not ticked
        Map<String, Double> best = PersonalBests.heaviest(before);
        assertEquals(70.0, best.get("b:squat"), 0.001);

        List<WorkoutSet> today = Arrays.asList(set("b", "b:squat", 8, 72.5, true, false),
                set("b", "b:lunge", 12, 16, true, false));
        Set<String> fresh = PersonalBests.newBests(today, best);
        assertTrue(fresh.contains("b:squat"));
        assertFalse(fresh.contains("b:lunge")); // first time ever isn't a "new best"
    }

    @Test
    public void weekGoal_countsWorkoutsMondayToSunday_andWeeksInARow() {
        LocalDate today = LocalDate.parse("2026-12-27"); // a Sunday
        List<Workout> all = Arrays.asList(workout("1", "2026-12-21", null), workout("2", "2026-12-23", null),
                workout("3", "2026-12-25", null),
                workout("4", "2026-12-14", null), workout("5", "2026-12-15", null),
                workout("6", "2026-12-16", null), workout("7", "2026-12-18", null));
        assertEquals(3, WeekGoal.thisWeek(all, today, UTC));
        // This week (3 of 3) and last week (4) met a goal of 3; the week before had none.
        assertEquals(2, WeekGoal.weeksInARow(all, 3, today, UTC));
        assertEquals(1, WeekGoal.weeksInARow(all, 4, today, UTC)); // this week not met yet, last week was
    }

    @Test
    public void rotation_suggestsTheRoutineDoneLongestAgo_neverDoneFirst() {
        Routine push = Routine.create("", "Push", 1), pull = Routine.create("", "Pull", 2), legs = Routine.create("", "Legs", 3);
        List<Workout> done = Arrays.asList(workout("1", "2026-12-25", push.id), workout("2", "2026-12-23", pull.id),
                workout("3", "2026-12-21", legs.id));
        assertEquals(legs.id, Rotation.next(Arrays.asList(push, pull, legs), done).id);
        Routine arms = Routine.create("", "Arms", 4);
        assertEquals(arms.id, Rotation.next(Arrays.asList(push, pull, legs, arms), done).id);
        assertNull(Rotation.next(Collections.emptyList(), done));
    }

    @Test
    public void oneRepMax_epley_onlyUpToTwelveReps() {
        assertEquals(91.83, OneRepMax.estimate(72.5, 8), 0.01);
        assertEquals(100.0, OneRepMax.estimate(100, 1), 0.001);
        assertEquals(0.0, OneRepMax.estimate(40, 20), 0.001);
    }

    @Test
    public void units_poundsInTheUsLiberiaMyanmar_kgElsewhere_andConvert() {
        assertEquals(Units.LB, Units.forRegion(Locale.US));
        assertEquals(Units.KG, Units.forRegion(Locale.UK));
        assertEquals(Units.KG, Units.forRegion(Locale.forLanguageTag("en-IN")));
        assertEquals(160.0, Units.show(72.57, Units.LB), 0.1);
        assertEquals(72.57, Units.toKg(160, Units.LB), 0.01);
        assertEquals(72.5, Units.show(72.5, Units.KG), 0.001);
    }

    @Test
    public void lastTime_givesTheMostRecentTickedSetsOfAnExercise() {
        Workout older = workout("o", "2026-12-14", null), newer = workout("n", "2026-12-21", null);
        List<WorkoutSet> sets = Arrays.asList(set("o", "b:squat", 8, 65, true, false),
                set("n", "b:squat", 8, 70, true, false), set("n", "b:squat", 6, 70, true, false),
                set("n", "b:squat", 8, 90, false, false));
        List<WorkoutSet> last = LastTime.of("b:squat", Arrays.asList(older, newer), sets);
        assertEquals(2, last.size());
        assertEquals(70.0, last.get(0).weightKg, 0.001);
        assertEquals(6, last.get(1).reps);
    }
}
