package com.vitalflow.app.data.fitness;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Your training as plain numbers for the assistant (coach line, chat): the week against the goal,
 * recent workouts and each exercise's best and last set, in kg. No name, nothing else about you.
 */
public final class FitnessForAi {

    private static final int RECENT = 6;
    private static final int EXERCISES = 8;

    private FitnessForAi() {
    }

    public static String text(List<Workout> workouts, List<WorkoutSet> sets, int goal, LocalDate today, ZoneId zone) {
        List<Workout> done = new ArrayList<>();
        for (Workout w : workouts) if (!w.isGoing()) done.add(w);
        done.sort((a, b) -> Long.compare(b.startedAt, a.startedAt));
        StringBuilder out = new StringBuilder();
        out.append("Weekly goal: ").append(goal).append(" workouts. ");
        if (done.isEmpty()) return out.append("No workouts logged yet.").toString();

        out.append("This week so far: ").append(WeekGoal.thisWeek(done, today, zone)).append(". ");
        LocalDate monday = WeekGoal.weekStart(today);
        out.append("The 4 weeks before: ");
        for (int i = 1; i <= 4; i++) {
            out.append(WeekGoal.inWeek(done, monday.minusWeeks(i), zone)).append(i < 4 ? ", " : ". ");
        }
        out.append("Weeks in a row at the goal: ").append(WeekGoal.weeksInARow(done, goal, today, zone)).append(". ");
        LocalDate last = Instant.ofEpochMilli(done.get(0).startedAt).atZone(zone).toLocalDate();
        out.append("Days since the last workout: ").append(ChronoUnit.DAYS.between(last, today)).append(".\n");

        Map<String, Integer> setsPerWorkout = new HashMap<>();
        for (WorkoutSet s : sets) if (s.counts()) setsPerWorkout.merge(s.workoutId, 1, Integer::sum);
        out.append("Recent workouts, newest first: ");
        for (int i = 0; i < Math.min(RECENT, done.size()); i++) {
            Workout w = done.get(i);
            LocalDate d = Instant.ofEpochMilli(w.startedAt).atZone(zone).toLocalDate();
            out.append(i > 0 ? "; " : "").append(d).append(" ").append(w.name).append(", ").append(w.minutes()).append(" min");
            if (w.fromHealthConnect()) {
                if (w.distanceM > 0) out.append(String.format(Locale.ROOT, ", %.1f km", w.distanceM / 1000));
            } else {
                out.append(", ").append(setsPerWorkout.getOrDefault(w.id, 0)).append(" sets");
            }
        }
        out.append(".\n");

        Map<String, Long> started = new HashMap<>();
        for (Workout w : done) started.put(w.id, w.startedAt);
        Map<String, WorkoutSet> best = new LinkedHashMap<>();
        Map<String, WorkoutSet> latest = new LinkedHashMap<>();
        List<WorkoutSet> ordered = new ArrayList<>();
        for (WorkoutSet s : sets) if (s.counts() && started.containsKey(s.workoutId)) ordered.add(s);
        ordered.sort((a, b) -> Long.compare(started.get(b.workoutId), started.get(a.workoutId)));
        for (WorkoutSet s : ordered) {
            latest.putIfAbsent(s.exerciseId, s);
            WorkoutSet b = best.get(s.exerciseId);
            if (b == null || s.weightKg > b.weightKg) best.put(s.exerciseId, s);
        }
        if (!latest.isEmpty()) {
            out.append("Exercises, most recent first: ");
            int n = 0;
            for (Map.Entry<String, WorkoutSet> e : latest.entrySet()) {
                if (n++ >= EXERCISES) break;
                WorkoutSet b = best.get(e.getKey());
                WorkoutSet l = e.getValue();
                out.append(n > 1 ? "; " : "").append(l.exerciseName).append(": best ").append(kg(b.weightKg))
                        .append(" kg x ").append(b.reps).append(", last ").append(kg(l.weightKg)).append(" kg x ").append(l.reps);
            }
            out.append(".");
        }
        return out.toString();
    }

    private static String kg(double kg) {
        return kg == Math.rint(kg) ? String.valueOf((long) kg) : String.format(Locale.ROOT, "%.1f", kg);
    }
}
