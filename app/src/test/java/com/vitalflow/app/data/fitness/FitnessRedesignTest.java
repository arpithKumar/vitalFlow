package com.vitalflow.app.data.fitness;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Rules behind the redesigned Fitness pages (docs/design/lumen-v5-fitness-redesign.html). */
public class FitnessRedesignTest {

    private static final ZoneId ZONE = ZoneId.of("UTC");
    /** A Sunday. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 27);

    private static Workout w(String id, LocalDateTime start, int minutes) {
        Workout w = new Workout(id, "", id);
        w.startedAt = start.atZone(ZONE).toInstant().toEpochMilli();
        w.endedAt = w.startedAt + minutes * 60_000L;
        return w;
    }

    private static WorkoutSet set(String workoutId, String exercise, int position, int index, int reps, double kg, boolean done) {
        WorkoutSet s = new WorkoutSet(workoutId + exercise + index, workoutId, "", exercise, exercise);
        s.position = position;
        s.setIndex = index;
        s.reps = reps;
        s.weightKg = kg;
        s.done = done;
        return s;
    }

    private static final Map<String, String> MUSCLE = Map.of("b:squat", "Legs", "b:treadmill", "Cardio",
            "b:bike", "Cardio", "b:cat_cow", "Mobility");

    // ---- Kind of training ----

    @Test
    public void kind_ofRoutine_followsMostSets() {
        List<RoutineStep> cardio = List.of(new RoutineStep("b:squat", "Squat", 2, 10, 60),
                new RoutineStep("b:treadmill", "Treadmill", 1, 1, 0), new RoutineStep("b:bike", "Bike", 2, 1, 0));
        assertEquals(TrainingKind.CARDIO, TrainingKind.ofRoutine(cardio, MUSCLE::get));
        List<RoutineStep> tie = List.of(new RoutineStep("b:squat", "Squat", 2, 10, 60),
                new RoutineStep("b:cat_cow", "Cat-cow", 2, 10, 0));
        assertEquals(TrainingKind.STRENGTH, TrainingKind.ofRoutine(tie, MUSCLE::get));
        assertEquals(TrainingKind.STRENGTH, TrainingKind.ofRoutine(List.of(), MUSCLE::get));
        // An exercise not known (deleted custom one) counts as strength.
        assertEquals(TrainingKind.STRENGTH, TrainingKind.ofRoutine(List.of(new RoutineStep("c:gone", "Gone", 3, 10, 60)), MUSCLE::get));
    }

    @Test
    public void kind_ofHealthConnectActivity() {
        assertEquals(TrainingKind.CARDIO, TrainingKind.ofActivity("Walking"));
        assertEquals(TrainingKind.CARDIO, TrainingKind.ofActivity("Running on a treadmill"));
        assertEquals(TrainingKind.MOBILITY, TrainingKind.ofActivity("Yoga"));
        assertEquals(TrainingKind.MOBILITY, TrainingKind.ofActivity("Stretching"));
        assertEquals(TrainingKind.STRENGTH, TrainingKind.ofActivity("Weightlifting"));
        assertEquals(TrainingKind.STRENGTH, TrainingKind.ofActivity(null));
    }

    @Test
    public void library_hasMobilityExercises() {
        int n = 0;
        for (ExerciseLibrary.Exercise e : ExerciseLibrary.ALL) if (e.muscle().equals("Mobility")) n++;
        assertEquals(6, n);
        assertEquals("Mobility", ExerciseLibrary.MUSCLES.get(ExerciseLibrary.MUSCLES.size() - 1));
    }

    // ---- About how long a routine takes ----

    @Test
    public void estimate_setsPlusRestBetween_roundedUpToFive() {
        List<RoutineStep> steps = List.of(new RoutineStep("a", "A", 3, 10, 90), new RoutineStep("b", "B", 3, 10, 90),
                new RoutineStep("c", "C", 3, 10, 90));
        // 9 sets × 40 s + 8 rests × 90 s = 1,080 s = 18 min → 20.
        assertEquals(20, RoutineEstimate.minutes(steps));
        assertEquals(5, RoutineEstimate.minutes(List.of(new RoutineStep("a", "A", 1, 10, 90))));
        assertEquals(0, RoutineEstimate.minutes(List.of()));
    }

    // ---- This week's rings ----

    @Test
    public void rings_countThisWeekOnly_andCompareSetsWithLastWeek() {
        Workout mon = w("mon", LocalDateTime.of(2026, 12, 21, 7, 0), 40);
        Workout sat = w("sat", LocalDateTime.of(2026, 12, 26, 18, 0), 50);
        Workout lastWeek = w("last", LocalDateTime.of(2026, 12, 18, 18, 0), 45);
        Workout going = w("going", LocalDateTime.of(2026, 12, 27, 9, 0), 0);
        going.endedAt = 0;
        List<WorkoutSet> sets = List.of(set("mon", "b:squat", 0, 0, 10, 60, true), set("mon", "b:squat", 0, 1, 10, 60, true),
                set("sat", "b:squat", 0, 0, 10, 60, true), set("sat", "b:squat", 0, 1, 10, 60, false),
                set("last", "b:squat", 0, 0, 10, 60, true), set("going", "b:squat", 0, 0, 10, 60, true));

        WeekRings r = WeekRings.of(List.of(mon, sat, lastWeek, going), sets, 3, TODAY, ZONE);

        assertEquals(2, r.workouts());
        assertEquals(3, r.goal());
        assertEquals(90, r.minutes());
        assertEquals(150, r.minutesGoal());
        assertEquals(3, r.sets());
        assertEquals(1, r.setsLastWeek());
    }

    // ---- Today ----

    @Test
    public void today_listsFinishedWorkouts_andTheRoutineDueUntilOneIsDone() {
        Routine push = new Routine("push", "", "Push");
        push.createdAt = 1;
        Routine legs = new Routine("legs", "", "Legs");
        legs.createdAt = 2;
        Workout walk = w("hc:1", LocalDateTime.of(2026, 12, 27, 7, 0), 26);
        walk.source = Workout.SOURCE_HEALTH_CONNECT;
        Workout pushTue = w("t", LocalDateTime.of(2026, 12, 22, 18, 0), 40);
        pushTue.routineId = "push";
        Workout yesterday = w("y", LocalDateTime.of(2026, 12, 26, 18, 0), 30);

        TodayPlan plan = TodayPlan.of(List.of(walk, pushTue, yesterday), List.of(push, legs), TODAY, ZONE);
        assertEquals(1, plan.done().size());
        assertEquals("hc:1", plan.done().get(0).id);
        assertEquals("legs", plan.due().id); // never done, so it's next

        Workout legsToday = w("l", LocalDateTime.of(2026, 12, 27, 9, 0), 45);
        legsToday.routineId = "legs";
        TodayPlan after = TodayPlan.of(List.of(legsToday, walk, pushTue), List.of(push, legs), TODAY, ZONE);
        assertEquals(2, after.done().size());
        assertEquals("hc:1", after.done().get(0).id); // earliest first
        assertNull(after.due());

        assertNull(TodayPlan.of(List.of(walk), List.of(), TODAY, ZONE).due());
    }

    // ---- Progress bars ----

    @Test
    public void bars_week_isTheLastSevenDays() {
        List<Workout> all = List.of(w("a", LocalDateTime.of(2026, 12, 21, 7, 0), 30), w("b", LocalDateTime.of(2026, 12, 21, 18, 0), 30),
                w("c", LocalDateTime.of(2026, 12, 27, 7, 0), 60), w("d", LocalDateTime.of(2026, 12, 20, 7, 0), 30),
                w("e", LocalDateTime.of(2026, 12, 14, 7, 0), 30));
        TrainingBars b = TrainingBars.of(all, List.of(), TrainingBars.Period.WEEK, 3, TODAY, ZONE);
        assertEquals(LocalDate.of(2026, 12, 21), b.starts().get(0));
        assertArrayEquals(new int[]{2, 0, 0, 0, 0, 0, 1}, b.counts());
        assertEquals(6, b.current());
        assertEquals(0, b.goal()); // the goal is per week, so no line per day
        assertEquals(3, b.total());
        assertEquals(2, b.previousTotal()); // Dec 14–20
        assertEquals(120, b.minutes());
    }

    @Test
    public void bars_month_isOneBarPerWeekAgainstTheGoal() {
        List<Workout> all = new ArrayList<>();
        all.add(w("nov30", LocalDateTime.of(2026, 11, 30, 7, 0), 30)); // Mon of the week with Dec 1
        all.add(w("dec2", LocalDateTime.of(2026, 12, 2, 7, 0), 30));
        all.add(w("dec27", LocalDateTime.of(2026, 12, 27, 7, 0), 30));
        all.add(w("nov10", LocalDateTime.of(2026, 11, 10, 7, 0), 30));
        List<WorkoutSet> sets = List.of(set("dec2", "b:squat", 0, 0, 10, 50, true), set("nov30", "b:squat", 0, 0, 10, 50, true));
        TrainingBars b = TrainingBars.of(all, sets, TrainingBars.Period.MONTH, 3, TODAY, ZONE);
        // Weeks starting Nov 30, Dec 7, 14, 21, 28 (Dec 31 is in the last one).
        assertEquals(5, b.starts().size());
        assertEquals(LocalDate.of(2026, 11, 30), b.starts().get(0));
        assertArrayEquals(new int[]{2, 0, 0, 1, 0}, b.counts());
        assertEquals(3, b.current()); // Dec 21–27 holds today
        assertEquals(3, b.goal());
        assertEquals(2, b.total()); // December only
        assertEquals(2, b.previousTotal()); // November
        assertEquals(500.0, b.volumeKg(), 0.001); // December's sets only
    }

    @Test
    public void bars_year_isTwelveMonthsEndingThisOne() {
        List<Workout> all = List.of(w("jan", LocalDateTime.of(2026, 1, 5, 7, 0), 30), w("dec", LocalDateTime.of(2026, 12, 5, 7, 0), 30),
                w("old", LocalDateTime.of(2025, 12, 5, 7, 0), 30));
        TrainingBars b = TrainingBars.of(all, List.of(), TrainingBars.Period.YEAR, 3, TODAY, ZONE);
        assertEquals(12, b.starts().size());
        assertEquals(LocalDate.of(2026, 1, 1), b.starts().get(0));
        assertEquals(1, b.counts()[0]);
        assertEquals(1, b.counts()[11]);
        assertEquals(11, b.current());
        assertEquals(2, b.total());
        assertEquals(1, b.previousTotal());
    }

    // ---- Where you are in a focus workout ----

    @Test
    public void spot_isTheFirstSetNotDone() {
        List<WorkoutSet> sets = List.of(set("w", "b:squat", 0, 0, 10, 24, true), set("w", "b:squat", 0, 1, 10, 24, false),
                set("w", "b:squat", 0, 2, 10, 24, false), set("w", "b:lunge", 1, 0, 10, 0, false));
        FocusSpot s = FocusSpot.of(new ArrayList<>(List.of(sets.get(3), sets.get(1), sets.get(0), sets.get(2))));
        assertEquals(0, s.exercise());
        assertEquals(2, s.exercises());
        assertEquals("b:squat", s.current().exerciseId);
        assertEquals(1, s.current().setIndex);
        assertEquals(2, s.setNumber());
        assertEquals(3, s.setsInExercise());
        assertEquals("b:lunge", s.nextExerciseName());
    }

    @Test
    public void spot_allDone_staysOnTheLastExercise() {
        List<WorkoutSet> sets = List.of(set("w", "b:squat", 0, 0, 10, 24, true), set("w", "b:lunge", 1, 0, 10, 0, true));
        FocusSpot s = FocusSpot.of(sets);
        assertNull(s.current());
        assertEquals(1, s.exercise());
        assertNull(s.nextExerciseName());
        assertEquals(0, FocusSpot.of(List.of()).exercises());
    }

    @Test
    public void spot_at_aChosenExercise_isItsFirstSetNotDone() {
        List<WorkoutSet> sets = List.of(set("w", "b:squat", 0, 0, 10, 24, false), set("w", "b:lunge", 1, 0, 10, 0, true),
                set("w", "b:lunge", 1, 1, 8, 0, false), set("w", "b:row", 2, 0, 10, 30, true));
        FocusSpot s = FocusSpot.at(sets, 1);
        assertEquals(1, s.exercise());
        assertEquals(1, s.current().setIndex);
        assertEquals(2, s.setNumber());
        assertEquals("b:row", s.nextExerciseName());
        // Every set of it done: shows its last set, nothing to do.
        FocusSpot done = FocusSpot.at(sets, 2);
        assertNull(done.current());
        assertEquals(1, done.setNumber());
        // Out of range: clamped.
        assertEquals(2, FocusSpot.at(sets, 9).exercise());
        assertEquals(0, FocusSpot.at(sets, -1).exercise());
    }

    @Test
    public void rest_shareLeft_andTheLastThreeSeconds() {
        RestClock r = RestClock.start(60, 0);
        assertEquals(1f, r.shareLeft(60_000, 0), 0.001f);
        assertEquals(0.5f, r.shareLeft(60_000, 30_000), 0.001f);
        assertEquals(0f, r.shareLeft(60_000, 70_000), 0.001f);
        assertEquals(1f, r.shareLeft(0, 0), 0.001f); // unknown total: full
        assertEquals(false, r.finalSeconds(56_999));
        assertEquals(true, r.finalSeconds(57_000));
        assertEquals(false, r.finalSeconds(60_000)); // over
    }
}
