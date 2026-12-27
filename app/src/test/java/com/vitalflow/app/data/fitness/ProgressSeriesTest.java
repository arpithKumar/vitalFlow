package com.vitalflow.app.data.fitness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class ProgressSeriesTest {

    private static final long DAY = 86_400_000L;

    private static Workout w(String id, long at) {
        Workout w = new Workout();
        w.id = id;
        w.startedAt = at;
        w.endedAt = at + 3_600_000L;
        return w;
    }

    private static WorkoutSet s(String workout, double kg, int reps, boolean warmup) {
        WorkoutSet s = new WorkoutSet();
        s.id = workout + kg + reps;
        s.workoutId = workout;
        s.exerciseId = "b:squat";
        s.weightKg = kg;
        s.reps = reps;
        s.warmup = warmup;
        s.done = true;
        return s;
    }

    @Test
    public void heaviestWorkSetPerSession_inOrder_withBestsMarked() {
        List<Workout> ws = List.of(w("a", 0), w("b", 7 * DAY), w("c", 14 * DAY));
        List<WorkoutSet> sets = new ArrayList<>(List.of(
                s("a", 70, 8, false), s("a", 100, 1, true),
                s("b", 72.5, 8, false), s("b", 65, 10, false),
                s("c", 72.5, 6, false)));
        List<ProgressSeries.Point> points = ProgressSeries.of("b:squat", ws, sets, 0);
        assertEquals(3, points.size());
        assertEquals(70, points.get(0).kg(), 0.001);   // the warm-up never counts
        assertFalse(points.get(0).best());             // a first time isn't a best
        assertTrue(points.get(1).best());
        assertFalse(points.get(2).best());             // equal isn't heavier
        assertEquals(8, points.get(1).reps());
    }

    @Test
    public void range_keepsOnlyRecentSessions_butBestsCountEverything() {
        List<Workout> ws = List.of(w("a", 0), w("b", 40 * DAY), w("c", 50 * DAY));
        List<WorkoutSet> sets = List.of(s("a", 80, 5, false), s("b", 75, 5, false), s("c", 82, 5, false));
        List<ProgressSeries.Point> points = ProgressSeries.of("b:squat", ws, sets, 30 * DAY);
        assertEquals(2, points.size());
        assertFalse(points.get(0).best());
        assertTrue(points.get(1).best());
    }

    @Test
    public void unfinishedWorkoutsAndOtherExercises_areLeftOut() {
        Workout going = w("g", 5 * DAY);
        going.endedAt = 0;
        WorkoutSet other = s("a", 200, 5, false);
        other.exerciseId = "b:deadlift";
        assertTrue(ProgressSeries.of("b:squat", List.of(w("a", 0), going),
                List.of(other, s("g", 90, 5, false)), 0).isEmpty());
    }
}
