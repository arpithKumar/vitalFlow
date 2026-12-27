package com.vitalflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNull;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.utils.xlsx.XlsxReader;
import com.vitalflow.app.utils.xlsx.XlsxWriter;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everything "Export my data" writes comes back from "Restore from Excel". */
public class ExcelBackupTest {

    private static final ExcelBackup.Look LOOK = new ExcelBackup.Look() {
        @Override
        public int tab(String sheet) {
            return 0xFF336699;
        }

        @Override
        public String mood(int rating) {
            return "Good (" + rating + ")";
        }
    };

    private static ExcelBackup.Data roundTrip(ExcelBackup.Data data) throws IOException {
        XlsxWriter writer = new XlsxWriter();
        ExcelBackup.write(data, writer, LOOK);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        writer.write(bytes);
        return ExcelBackup.read(XlsxReader.read(new ByteArrayInputStream(bytes.toByteArray())));
    }

    private static ExcelBackup.Data sample() {
        ExcelBackup.Data d = new ExcelBackup.Data();
        Medication m = new Medication("Acnedap Gel", "On the pimples", "Cream", "09:00", "Dr Rao", "City Clinic",
                "2026-12-24", "2026-12-27", 0, 2, "Everyday", "");
        m.setDoseTimes("540,1020");
        m.setTimesTakenToday(1);
        m.setDbStatus("PENDING");
        m.setLastActionDate("2026-12-27");
        d.meds.add(m);
        d.vitals.add(new Vital("Blood Pressure", "120", "80", "mmHg", "2026-12-26 08:30:00", 0L, "Stressed", "Dizziness"));
        d.vitals.add(new Vital("Heart Rate", "72", null, "bpm", "2026-12-26 09:00:00", 0L, "", ""));
        DailyHealth logged = new DailyHealth("2026-12-26", 1750, 2500, 6400, "7h 30m", 4);
        logged.setSleepStart("23:05");
        logged.setSleepEnd("06:35");
        logged.setSleepByUser(true);
        d.days.add(logged);
        d.days.add(new DailyHealth("2026-12-25", 500, 2500, 0, "", 0));
        d.periods.add(new PeriodLog("2026-12-20", true, 2, "Cramps,Headache"));
        d.food.add(new FoodLog("2026-12-26", "13:15", "Dal rice", 450, "P: 15g, C: 70g, F: 8g"));
        MedicationHistory h = new MedicationHistory(m.getId(), "Acnedap Gel", "TAKEN");
        h.timestamp = java.time.LocalDateTime.of(2026, 12, 27, 9, 5, 41)
                .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() + 387;
        d.history.add(h);
        d.waterGoalMl = 2500;
        d.sleepGoalHours = 7.5f;
        return d;
    }

    @Test
    public void everySheetComesBack() throws IOException {
        ExcelBackup.Data in = sample();
        ExcelBackup.Data out = roundTrip(in);

        assertEquals(in.recordCount(), out.recordCount());

        Medication m = out.meds.get(0);
        Medication original = in.meds.get(0);
        assertEquals(original.getId(), m.getId());
        assertEquals("Acnedap Gel", m.getName());
        assertEquals("On the pimples", m.getDosage());
        assertEquals("Cream", m.getType());
        assertEquals("Dr Rao", m.getDoctorName());
        assertEquals("City Clinic", m.getHospitalName());
        assertEquals("2026-12-24", m.getStartDate());
        assertEquals("2026-12-27", m.getEndDate());
        assertEquals(0, m.getPillsLeft());
        assertEquals(2, m.getFrequencyPerDay());
        assertEquals(1, m.getTimesTakenToday());
        assertEquals("540,1020", m.getDoseTimes());

        Vital bp = out.vitals.get(0);
        assertEquals(in.vitals.get(0).getId(), bp.getId());
        assertEquals("120", bp.getValue1());
        assertEquals("80", bp.getValue2());
        assertEquals("mmHg", bp.getUnit());
        assertEquals("2026-12-26 08:30:00", bp.getDate());
        assertEquals("Stressed", bp.getContextTags());
        assertEquals("Dizziness", bp.getSymptoms());
        assertEquals(java.time.LocalDateTime.of(2026, 12, 26, 8, 30)
                .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), bp.getTimestamp());
        assertNull(out.vitals.get(1).getValue2());

        DailyHealth day = out.days.get(0);
        assertEquals("2026-12-26", day.getDate());
        assertEquals(1750, day.getWaterIntakeMl());
        assertEquals(2500, day.getWaterGoalMl());
        assertEquals(6400, day.getStepCount());
        assertEquals("7h 30m", day.getSleepDuration());
        assertEquals(4, day.getMoodRating());
        assertEquals("23:05", day.getSleepStart());
        assertEquals("06:35", day.getSleepEnd());
        assertTrue("a night the person logged stays theirs", day.isSleepByUser());
        assertEquals(0, out.days.get(1).getMoodRating());
        assertFalse(out.days.get(1).isSleepByUser());
        assertNull(out.days.get(1).getSleepStart());

        PeriodLog p = out.periods.get(0);
        assertEquals("2026-12-20", p.date);
        assertEquals(true, p.isFlow);
        assertEquals(2, p.flowIntensity);
        assertEquals("Cramps,Headache", p.symptoms);

        FoodLog f = out.food.get(0);
        assertEquals(in.food.get(0).id, f.id);
        assertEquals("13:15", f.time);
        assertEquals("Dal rice", f.foodName);
        assertEquals(450, f.calories);

        MedicationHistory h = out.history.get(0);
        assertEquals(in.history.get(0).syncId, h.syncId);
        // The file keeps whole seconds; the phone has milliseconds.
        assertEquals(in.history.get(0).timestamp / 1000, h.timestamp / 1000);
        assertEquals(original.getId(), h.medId);
        assertEquals("TAKEN", h.action);

        assertEquals(Integer.valueOf(2500), out.waterGoalMl);
        assertEquals(Float.valueOf(7.5f), out.sleepGoalHours);
    }

    @Test
    public void olderFiles_withoutTheNewColumns_stillRestore() {
        Map<String, List<List<String>>> wb = new HashMap<>();
        wb.put("Vitals", Arrays.asList(
                Arrays.asList("Date", "Type", "Value", "Unit", "Context/Notes"),
                Arrays.asList("2026-12-01 10:00:00", "Blood Pressure", "130/85", "mmHg", "Stressed Dizziness")));
        wb.put("Daily Stats", Arrays.asList(
                Arrays.asList("Date", "Steps", "Water (ml)", "Sleep", "Mood (1-5)"),
                Arrays.asList("2026-12-01", "5000", "1200", "6h 0m", "Okay (3)")));
        wb.put("Nutrition", Arrays.asList(
                Arrays.asList("Date", "Time", "Food", "Calories", "Macros"),
                Arrays.asList("2026-12-01", "08:00", "Poha", "250", "")));
        ExcelBackup.Data d = ExcelBackup.read(wb);
        assertEquals("130", d.vitals.get(0).getValue1());
        assertEquals("85", d.vitals.get(0).getValue2());
        assertEquals("Stressed Dizziness", d.vitals.get(0).getContextTags());
        assertEquals(1200, d.days.get(0).getWaterIntakeMl());
        assertEquals(Goals.DEFAULT_WATER_ML, d.days.get(0).getWaterGoalMl());
        assertEquals(3, d.days.get(0).getMoodRating());
        assertEquals("Poha", d.food.get(0).foodName);
        assertNull(d.waterGoalMl);
    }

    @Test
    public void badRows_areSkipped() {
        Map<String, List<List<String>>> wb = new HashMap<>();
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("Date", "Steps", "Water (ml)", "Sleep", "Mood (1-5)"));
        rows.add(Arrays.asList("not a date", "1", "2", "", ""));
        rows.add(Arrays.asList("2026-12-02", "100", "300", "", ""));
        wb.put("Daily Stats", rows);
        assertEquals(1, ExcelBackup.read(wb).days.size());
    }

    @Test
    public void moodCells() {
        assertEquals(4, ExcelBackup.mood("Good (4)"));
        assertEquals(2, ExcelBackup.mood("2"));
        assertEquals(0, ExcelBackup.mood(""));
        assertEquals(0, ExcelBackup.mood("Great"));
    }

    @Test
    public void workoutsAndSets_comeBackAsTheyWere() throws IOException {
        ExcelBackup.Data in = new ExcelBackup.Data();
        com.vitalflow.app.data.fitness.Workout w = new com.vitalflow.app.data.fitness.Workout("w1", "", "Legs");
        w.routineId = "r1";
        w.startedAt = 1_766_800_000_000L;
        w.endedAt = w.startedAt + 45 * 60_000L;
        w.note = "Felt strong";
        in.workouts.add(w);
        com.vitalflow.app.data.fitness.Workout run = new com.vitalflow.app.data.fitness.Workout("hc:9", "", "Run");
        run.source = com.vitalflow.app.data.fitness.Workout.SOURCE_HEALTH_CONNECT;
        run.activity = "Running";
        run.startedAt = 1_766_900_000_000L;
        run.endedAt = run.startedAt + 30 * 60_000L;
        in.workouts.add(run);
        com.vitalflow.app.data.fitness.WorkoutSet s = new com.vitalflow.app.data.fitness.WorkoutSet("s1", "w1", "", "squat", "Squat");
        s.position = 0;
        s.setIndex = 1;
        s.reps = 5;
        s.weightKg = 82.5;
        s.warmup = true;
        s.done = true;
        in.sets.add(s);

        ExcelBackup.Data out = roundTrip(in);

        assertEquals(2, out.workouts.size());
        com.vitalflow.app.data.fitness.Workout back = out.workouts.get(0);
        assertEquals("w1", back.id);
        assertEquals("Legs", back.name);
        assertEquals("r1", back.routineId);
        assertEquals(w.startedAt, back.startedAt);
        assertEquals(w.endedAt, back.endedAt);
        assertEquals("Felt strong", back.note);
        assertTrue(out.workouts.get(1).fromHealthConnect());
        assertEquals("Running", out.workouts.get(1).activity);
        assertEquals(1, out.sets.size());
        com.vitalflow.app.data.fitness.WorkoutSet set = out.sets.get(0);
        assertEquals("s1", set.id);
        assertEquals("w1", set.workoutId);
        assertEquals("squat", set.exerciseId);
        assertEquals("Squat", set.exerciseName);
        assertEquals(1, set.setIndex);
        assertEquals(5, set.reps);
        assertEquals(82.5, set.weightKg, 0.001);
        assertTrue(set.warmup);
        assertTrue(set.done);
        assertEquals(3, out.recordCount());
    }

    @Test
    public void routinesAndOwnExercises_comeBackAsTheyWere() throws IOException {
        ExcelBackup.Data in = new ExcelBackup.Data();
        com.vitalflow.app.data.fitness.Routine r = new com.vitalflow.app.data.fitness.Routine("r1", "", "Push day");
        r.steps = "bench|3|8|90\nc:abc|3|12|60";
        r.createdAt = 1_766_800_000_000L;
        in.routines.add(r);
        com.vitalflow.app.data.fitness.CustomExercise e = new com.vitalflow.app.data.fitness.CustomExercise("c:abc", "Hip thrust", "Glutes");
        e.equipment = "Barbell";
        in.exercises.add(e);

        ExcelBackup.Data out = roundTrip(in);

        assertEquals(1, out.routines.size());
        com.vitalflow.app.data.fitness.Routine back = out.routines.get(0);
        assertEquals("r1", back.id);
        assertEquals("Push day", back.name);
        assertEquals(r.steps, back.steps);
        assertEquals(r.createdAt, back.createdAt);
        assertEquals(1, out.exercises.size());
        com.vitalflow.app.data.fitness.CustomExercise ex = out.exercises.get(0);
        assertEquals("c:abc", ex.id);
        assertEquals("Hip thrust", ex.name);
        assertEquals("Glutes", ex.muscle);
        assertEquals("Barbell", ex.equipment);
        assertEquals(2, out.recordCount());
    }
}
