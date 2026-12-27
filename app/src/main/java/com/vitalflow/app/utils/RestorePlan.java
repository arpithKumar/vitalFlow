package com.vitalflow.app.utils;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Vital;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What a "Restore from Excel" writes: the records the phone does not have yet. A file is an older
 * copy, so anything already on the phone stays as it is; restoring the same file twice adds nothing.
 * Records are matched by ID, and rows from older files (no IDs) by their content. A day already on
 * the phone keeps its values and only gets what it is missing (water, steps, sleep, mood).
 * Goals in the file are restored.
 */
public final class RestorePlan {

    private RestorePlan() {
    }

    public static ExcelBackup.Data of(ExcelBackup.Data file, ExcelBackup.Data phone) {
        ExcelBackup.Data plan = new ExcelBackup.Data();

        Set<String> medIds = new HashSet<>();
        Set<String> medKeys = new HashSet<>();
        for (Medication m : phone.meds) {
            medIds.add(m.getId());
            medKeys.add(key(m));
        }
        for (Medication m : file.meds) {
            if (medIds.contains(m.getId()) || medKeys.contains(key(m))) continue;
            plan.meds.add(m);
            medIds.add(m.getId());
            medKeys.add(key(m));
        }

        Set<String> vitalIds = new HashSet<>();
        Set<String> vitalKeys = new HashSet<>();
        for (Vital v : phone.vitals) {
            vitalIds.add(v.getId());
            vitalKeys.add(key(v));
        }
        for (Vital v : file.vitals) {
            if (vitalIds.contains(v.getId()) || vitalKeys.contains(key(v))) continue;
            plan.vitals.add(v);
            vitalIds.add(v.getId());
            vitalKeys.add(key(v));
        }

        Map<String, DailyHealth> phoneDays = new HashMap<>();
        for (DailyHealth d : phone.days) phoneDays.put(d.getDate(), d);
        for (DailyHealth d : file.days) {
            DailyHealth onPhone = phoneDays.get(d.getDate());
            DailyHealth result = onPhone == null ? d : fillGaps(onPhone, d);
            if (result != null) {
                plan.days.add(result);
                phoneDays.put(d.getDate(), result);
            }
        }

        Set<String> periodDays = new HashSet<>();
        for (PeriodLog p : phone.periods) periodDays.add(p.date);
        for (PeriodLog p : file.periods) {
            if (periodDays.add(p.date)) plan.periods.add(p);
        }

        Set<String> foodIds = new HashSet<>();
        Set<String> foodKeys = new HashSet<>();
        for (FoodLog f : phone.food) {
            foodIds.add(f.id);
            foodKeys.add(key(f));
        }
        for (FoodLog f : file.food) {
            if (foodIds.contains(f.id) || foodKeys.contains(key(f))) continue;
            plan.food.add(f);
            foodIds.add(f.id);
            foodKeys.add(key(f));
        }

        Set<String> historyIds = new HashSet<>();
        Set<String> historyKeys = new HashSet<>();
        for (MedicationHistory h : phone.history) {
            historyIds.add(h.syncId);
            historyKeys.add(key(h));
        }
        for (MedicationHistory h : file.history) {
            if (historyIds.contains(h.syncId) || historyKeys.contains(key(h))) continue;
            plan.history.add(h);
            historyIds.add(h.syncId);
            historyKeys.add(key(h));
        }

        // Workouts and sets by ID; a set comes back only with its workout (on the phone or in this restore).
        Set<String> workoutIds = new HashSet<>();
        for (com.vitalflow.app.data.fitness.Workout w : phone.workouts) workoutIds.add(w.id);
        for (com.vitalflow.app.data.fitness.Workout w : file.workouts) {
            if (workoutIds.add(w.id)) plan.workouts.add(w);
        }
        Set<String> setIds = new HashSet<>();
        for (com.vitalflow.app.data.fitness.WorkoutSet set : phone.sets) setIds.add(set.id);
        for (com.vitalflow.app.data.fitness.WorkoutSet set : file.sets) {
            if (workoutIds.contains(set.workoutId) && setIds.add(set.id)) plan.sets.add(set);
        }
        Set<String> routineIds = new HashSet<>();
        for (com.vitalflow.app.data.fitness.Routine r : phone.routines) routineIds.add(r.id);
        for (com.vitalflow.app.data.fitness.Routine r : file.routines) {
            if (routineIds.add(r.id)) plan.routines.add(r);
        }
        // Your own exercises by ID, and by name too: the same one made again on another phone isn't doubled.
        Set<String> exerciseIds = new HashSet<>();
        Set<String> exerciseNames = new HashSet<>();
        for (com.vitalflow.app.data.fitness.CustomExercise e : phone.exercises) {
            exerciseIds.add(e.id);
            exerciseNames.add(e.name.trim().toLowerCase(java.util.Locale.ROOT));
        }
        for (com.vitalflow.app.data.fitness.CustomExercise e : file.exercises) {
            String name = e.name.trim().toLowerCase(java.util.Locale.ROOT);
            if (!exerciseIds.contains(e.id) && exerciseNames.add(name)) {
                exerciseIds.add(e.id);
                plan.exercises.add(e);
            }
        }

        plan.waterGoalMl = file.waterGoalMl;
        plan.sleepGoalHours = file.sleepGoalHours;
        return plan;
    }

    private static void copySleep(DailyHealth from, DailyHealth to) {
        to.setSleepStart(from.getSleepStart());
        to.setSleepEnd(from.getSleepEnd());
        to.setSleepByUser(from.isSleepByUser());
    }

    /** The phone's day with the values it is missing taken from the file; null if nothing is missing. */
    @Nullable
    private static DailyHealth fillGaps(DailyHealth phone, DailyHealth file) {
        boolean changed = false;
        DailyHealth out = new DailyHealth(phone.getDate(), phone.getWaterIntakeMl(), phone.getWaterGoalMl(),
                phone.getStepCount(), phone.getSleepDuration(), phone.getMoodRating());
        copySleep(phone, out);
        if (out.getWaterIntakeMl() <= 0 && file.getWaterIntakeMl() > 0) {
            out.setWaterIntakeMl(file.getWaterIntakeMl());
            changed = true;
        }
        if (out.getStepCount() <= 0 && file.getStepCount() > 0) {
            out.setStepCount(file.getStepCount());
            changed = true;
        }
        if (noSleep(out.getSleepDuration()) && !noSleep(file.getSleepDuration())) {
            out.setSleepDuration(file.getSleepDuration());
            copySleep(file, out);
            changed = true;
        }
        if (out.getMoodRating() <= 0 && file.getMoodRating() > 0) {
            out.setMoodRating(file.getMoodRating());
            changed = true;
        }
        return changed ? out : null;
    }

    private static boolean noSleep(@Nullable String sleep) {
        return sleep == null || sleep.trim().isEmpty() || sleep.trim().equals("0h 0m");
    }

    private static String key(Medication m) {
        return lower(m.getName()) + "|" + m.getStartDate();
    }

    private static String key(Vital v) {
        return v.getType() + "|" + v.getDate() + "|" + v.getValue1() + "|" + v.getValue2();
    }

    private static String key(FoodLog f) {
        return f.date + "|" + f.time + "|" + lower(f.foodName);
    }

    private static String key(MedicationHistory h) {
        // To the second: a file keeps whole seconds, the phone milliseconds.
        return lower(h.medName) + "|" + h.action + "|" + h.timestamp / 1000;
    }

    private static String lower(@Nullable String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }
}
