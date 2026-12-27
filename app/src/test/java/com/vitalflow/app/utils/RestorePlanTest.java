package com.vitalflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Vital;

import org.junit.Test;

/** Restoring adds what the phone is missing, never duplicates, and never overwrites newer data. */
public class RestorePlanTest {

    private static Medication med(String name, String start) {
        return new Medication(name, "1 tablet", "Pill", "08:00", "", "", start, "Forever", 10, 1, "Everyday", "");
    }

    @Test
    public void emptyPhone_getsEverything() {
        ExcelBackup.Data file = new ExcelBackup.Data();
        file.meds.add(med("A", "2026-12-01"));
        file.vitals.add(new Vital("Heart Rate", "70", null, "bpm", "2026-12-01 08:00:00", 1L, "", ""));
        file.days.add(new DailyHealth("2026-12-01", 1000, 2000, 300, "7h 0m", 3));
        file.periods.add(new PeriodLog("2026-12-01", true, 2, ""));
        file.food.add(new FoodLog("2026-12-01", "08:00", "Idli", 200, ""));
        file.history.add(new MedicationHistory("id", "A", "TAKEN"));
        ExcelBackup.Data plan = RestorePlan.of(file, new ExcelBackup.Data());
        assertEquals(6, plan.recordCount());
    }

    @Test
    public void sameFileTwice_addsNothing() {
        ExcelBackup.Data file = new ExcelBackup.Data();
        Medication m = med("A", "2026-12-01");
        Vital v = new Vital("Heart Rate", "70", null, "bpm", "2026-12-01 08:00:00", 1L, "", "");
        FoodLog f = new FoodLog("2026-12-01", "08:00", "Idli", 200, "");
        MedicationHistory h = new MedicationHistory("id", "A", "TAKEN");
        h.timestamp = 5L;
        file.meds.add(m);
        file.vitals.add(v);
        file.food.add(f);
        file.history.add(h);
        file.periods.add(new PeriodLog("2026-12-01", true, 2, ""));
        file.days.add(new DailyHealth("2026-12-01", 1000, 2000, 300, "7h 0m", 3));
        // The phone already holds exactly these (same ids), e.g. after a first restore.
        ExcelBackup.Data phone = RestorePlan.of(file, new ExcelBackup.Data());
        assertEquals(0, RestorePlan.of(file, phone).recordCount());
    }

    @Test
    public void olderFilesWithoutIds_areMatchedByContent() {
        ExcelBackup.Data phone = new ExcelBackup.Data();
        phone.meds.add(med("Metformin", "2026-11-01"));
        phone.vitals.add(new Vital("Weight", "70", null, "kg", "2026-12-01 08:00:00", 1L, "", ""));
        phone.food.add(new FoodLog("2026-12-01", "08:00", "Idli", 200, ""));
        ExcelBackup.Data file = new ExcelBackup.Data();
        file.meds.add(med("metformin", "2026-11-01"));                         // new random id, same medicine
        file.vitals.add(new Vital("Weight", "70", null, "kg", "2026-12-01 08:00:00", 1L, "", ""));
        file.food.add(new FoodLog("2026-12-01", "08:00", "Idli", 200, ""));
        assertEquals(0, RestorePlan.of(file, phone).recordCount());
    }

    @Test
    public void aDayOnThePhone_keepsItsValues_andGetsWhatIsMissing() {
        ExcelBackup.Data phone = new ExcelBackup.Data();
        phone.days.add(new DailyHealth("2026-12-26", 0, 2000, 4200, "0h 0m", 0)); // steps came from the sensor
        ExcelBackup.Data file = new ExcelBackup.Data();
        file.days.add(new DailyHealth("2026-12-26", 1500, 2500, 3000, "7h 0m", 4));
        ExcelBackup.Data plan = RestorePlan.of(file, phone);
        assertEquals(1, plan.days.size());
        DailyHealth d = plan.days.get(0);
        assertEquals(1500, d.getWaterIntakeMl());   // missing on the phone: from the file
        assertEquals(4200, d.getStepCount());       // the phone's own count stays
        assertEquals("7h 0m", d.getSleepDuration());
        assertEquals(4, d.getMoodRating());
        assertEquals(2000, d.getWaterGoalMl());     // the phone's goal for that day stays
    }

    @Test
    public void aDayWithNothingMissing_isLeftAlone() {
        ExcelBackup.Data phone = new ExcelBackup.Data();
        phone.days.add(new DailyHealth("2026-12-26", 900, 2000, 4200, "6h 0m", 2));
        ExcelBackup.Data file = new ExcelBackup.Data();
        file.days.add(new DailyHealth("2026-12-26", 1500, 2500, 3000, "7h 0m", 4));
        assertTrue(RestorePlan.of(file, phone).days.isEmpty());
    }

    @Test
    public void aPeriodDayOnThePhone_isKept() {
        ExcelBackup.Data phone = new ExcelBackup.Data();
        phone.periods.add(new PeriodLog("2026-12-01", true, 3, "Cramps"));
        ExcelBackup.Data file = new ExcelBackup.Data();
        file.periods.add(new PeriodLog("2026-12-01", true, 1, ""));
        assertTrue(RestorePlan.of(file, phone).periods.isEmpty());
    }

    @Test
    public void goalsComeBack() {
        ExcelBackup.Data file = new ExcelBackup.Data();
        file.waterGoalMl = 3000;
        file.sleepGoalHours = 8f;
        ExcelBackup.Data plan = RestorePlan.of(file, new ExcelBackup.Data());
        assertEquals(Integer.valueOf(3000), plan.waterGoalMl);
        assertEquals(Float.valueOf(8f), plan.sleepGoalHours);
    }

    @Test
    public void doseHistory_fromAFile_isNotDuplicated() {
        MedicationHistory onPhone = new MedicationHistory("m1", "Amlodipine", "TAKEN");
        onPhone.timestamp = 1798366352387L;               // milliseconds
        onPhone.syncId = "abc";
        ExcelBackup.Data phone = new ExcelBackup.Data();
        phone.history.add(onPhone);

        MedicationHistory sameId = new MedicationHistory("m1", "Amlodipine", "TAKEN");
        sameId.timestamp = 1798366352000L;                 // the file keeps whole seconds
        sameId.syncId = "abc";
        MedicationHistory olderFile = new MedicationHistory("m1", "Amlodipine", "TAKEN");
        olderFile.timestamp = 1798366352000L;
        olderFile.syncId = "random-new-id";                // files before ids get a new one on reading
        ExcelBackup.Data file = new ExcelBackup.Data();
        file.history.add(sameId);
        file.history.add(olderFile);

        assertTrue(RestorePlan.of(file, phone).history.isEmpty());
    }

    @Test
    public void ownSleep_onThePhone_isKeptWhenTheFileFillsOtherGaps() {
        DailyHealth onPhone = new DailyHealth("2026-12-26", 0, 2000, 0, "7h 20m", 0);
        onPhone.setSleepStart("23:15");
        onPhone.setSleepEnd("06:35");
        onPhone.setSleepByUser(true);
        ExcelBackup.Data phone = new ExcelBackup.Data();
        phone.days.add(onPhone);
        ExcelBackup.Data file = new ExcelBackup.Data();
        file.days.add(new DailyHealth("2026-12-26", 1500, 2000, 3000, "6h 0m", 4));

        DailyHealth d = RestorePlan.of(file, phone).days.get(0);
        assertEquals(1500, d.getWaterIntakeMl());
        assertEquals("7h 20m", d.getSleepDuration());
        assertEquals("23:15", d.getSleepStart());
        assertEquals("06:35", d.getSleepEnd());
        assertTrue(d.isSleepByUser());
    }

    @Test
    public void ownSleep_fromTheFile_fillsANightThePhoneLacks() {
        ExcelBackup.Data phone = new ExcelBackup.Data();
        phone.days.add(new DailyHealth("2026-12-26", 900, 2000, 0, "0h 0m", 0));
        DailyHealth inFile = new DailyHealth("2026-12-26", 900, 2000, 0, "7h 20m", 0);
        inFile.setSleepStart("23:15");
        inFile.setSleepEnd("06:35");
        inFile.setSleepByUser(true);
        ExcelBackup.Data file = new ExcelBackup.Data();
        file.days.add(inFile);

        DailyHealth d = RestorePlan.of(file, phone).days.get(0);
        assertEquals("7h 20m", d.getSleepDuration());
        assertEquals("23:15", d.getSleepStart());
        assertTrue(d.isSleepByUser());
    }

    @Test
    public void workouts_onlyNewOnesAreAdded_andSetsOnlyWithTheirWorkout() {
        ExcelBackup.Data phone = new ExcelBackup.Data();
        phone.workouts.add(new com.vitalflow.app.data.fitness.Workout("w1", "", "Legs (edited)"));
        phone.sets.add(new com.vitalflow.app.data.fitness.WorkoutSet("s1", "w1", "", "squat", "Squat"));
        ExcelBackup.Data file = new ExcelBackup.Data();
        file.workouts.add(new com.vitalflow.app.data.fitness.Workout("w1", "", "Legs"));
        file.workouts.add(new com.vitalflow.app.data.fitness.Workout("w2", "", "Push"));
        file.sets.add(new com.vitalflow.app.data.fitness.WorkoutSet("s1", "w1", "", "squat", "Squat"));
        file.sets.add(new com.vitalflow.app.data.fitness.WorkoutSet("s2", "w2", "", "bench", "Bench"));
        file.sets.add(new com.vitalflow.app.data.fitness.WorkoutSet("s3", "gone", "", "row", "Row"));

        ExcelBackup.Data plan = RestorePlan.of(file, phone);

        assertEquals(1, plan.workouts.size());
        assertEquals("w2", plan.workouts.get(0).id);
        assertEquals(1, plan.sets.size());
        assertEquals("s2", plan.sets.get(0).id);
    }

    @Test
    public void routinesAndOwnExercises_onlyNewOnesAreAdded() {
        ExcelBackup.Data phone = new ExcelBackup.Data();
        phone.routines.add(new com.vitalflow.app.data.fitness.Routine("r1", "", "Push (edited)"));
        phone.exercises.add(new com.vitalflow.app.data.fitness.CustomExercise("c:1", "Hip thrust", "Glutes"));
        ExcelBackup.Data file = new ExcelBackup.Data();
        file.routines.add(new com.vitalflow.app.data.fitness.Routine("r1", "", "Push"));
        file.routines.add(new com.vitalflow.app.data.fitness.Routine("r2", "", "Legs"));
        file.exercises.add(new com.vitalflow.app.data.fitness.CustomExercise("c:1", "Hip thrust", "Glutes"));
        file.exercises.add(new com.vitalflow.app.data.fitness.CustomExercise("c:2", "hip THRUST", "Glutes"));
        file.exercises.add(new com.vitalflow.app.data.fitness.CustomExercise("c:3", "Nordic curl", "Hamstrings"));

        ExcelBackup.Data plan = RestorePlan.of(file, phone);

        assertEquals(1, plan.routines.size());
        assertEquals("r2", plan.routines.get(0).id);
        // Same id, or the same name made again on another phone: not added twice.
        assertEquals(1, plan.exercises.size());
        assertEquals("c:3", plan.exercises.get(0).id);
    }
}
