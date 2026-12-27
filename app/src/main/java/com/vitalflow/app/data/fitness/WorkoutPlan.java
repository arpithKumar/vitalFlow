package com.vitalflow.app.data.fitness;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Building a workout's sets from a routine, and a routine from a finished workout. */
public final class WorkoutPlan {

    private WorkoutPlan() {
    }

    /**
     * The sets to do, pre-filled from the last time each exercise was done (a set beyond what was done
     * repeats the last one); an exercise never done gets the routine's reps and no weight yet.
     */
    public static List<WorkoutSet> fromRoutine(Workout workout, List<RoutineStep> steps, List<Workout> past,
                                               List<WorkoutSet> pastSets) {
        List<WorkoutSet> plan = new ArrayList<>();
        for (int pos = 0; pos < steps.size(); pos++) {
            RoutineStep step = steps.get(pos);
            plan.addAll(forExercise(workout, step.exerciseId(), step.exerciseName(), pos, Math.max(1, step.sets()),
                    step.reps(), past, pastSets));
        }
        return plan;
    }

    /** Sets for one exercise added to a workout. */
    public static List<WorkoutSet> forExercise(Workout workout, String exerciseId, String name, int position, int sets,
                                               int reps, List<Workout> past, List<WorkoutSet> pastSets) {
        List<WorkoutSet> last = LastTime.of(exerciseId, past, pastSets);
        int count = sets > 0 ? sets : Math.max(1, last.size());
        List<WorkoutSet> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int r = reps;
            double kg = 0;
            if (!last.isEmpty()) {
                WorkoutSet from = last.get(Math.min(i, last.size() - 1));
                r = from.reps;
                kg = from.weightKg;
            }
            out.add(WorkoutSet.plan(workout, exerciseId, name, position, i, r, kg));
        }
        return out;
    }

    /** Exercises were added (and ticked) or taken out, compared with the routine. */
    public static boolean routineChanged(List<RoutineStep> steps, List<WorkoutSet> sets) {
        Set<String> planned = new LinkedHashSet<>();
        for (RoutineStep s : steps) planned.add(s.exerciseId());
        Set<String> done = new LinkedHashSet<>();
        Set<String> listed = new LinkedHashSet<>();
        for (WorkoutSet s : sets) {
            listed.add(s.exerciseId);
            if (s.done) done.add(s.exerciseId);
        }
        if (done.isEmpty()) return false;
        // Added: ticked but not planned. Removed: planned but taken out of the workout (left unticked is not removed).
        for (String id : done) if (!planned.contains(id)) return true;
        for (String id : planned) if (!listed.contains(id)) return true;
        return false;
    }

    /**
     * A routine from what was done: exercises in order, ticked work sets, reps of the first set; rest
     * kept from the old routine, else {@code defaultRest}.
     */
    public static List<RoutineStep> stepsFrom(List<WorkoutSet> sets, List<RoutineStep> old, int defaultRest) {
        Map<String, Integer> rest = new LinkedHashMap<>();
        for (RoutineStep s : old) rest.put(s.exerciseId(), s.restSeconds());
        Map<String, List<WorkoutSet>> byExercise = new LinkedHashMap<>();
        List<WorkoutSet> ordered = new ArrayList<>(sets);
        ordered.sort((a, b) -> a.position != b.position ? Integer.compare(a.position, b.position)
                : Integer.compare(a.setIndex, b.setIndex));
        for (WorkoutSet s : ordered) {
            if (s.done && !s.warmup) byExercise.computeIfAbsent(s.exerciseId, k -> new ArrayList<>()).add(s);
        }
        List<RoutineStep> out = new ArrayList<>();
        for (Map.Entry<String, List<WorkoutSet>> e : byExercise.entrySet()) {
            WorkoutSet first = e.getValue().get(0);
            out.add(new RoutineStep(e.getKey(), first.exerciseName, e.getValue().size(), first.reps,
                    rest.getOrDefault(e.getKey(), defaultRest)));
        }
        return out;
    }
}
