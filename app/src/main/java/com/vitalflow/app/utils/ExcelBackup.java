package com.vitalflow.app.utils;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.utils.xlsx.XlsxWriter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Excel backup: which sheets and columns "Export my data" writes and "Restore from Excel" reads
 * back. Both sides live here so nothing exported can be missed on restore.
 *
 * <p>Sheet and column names never change (older files must still restore); new columns are only
 * added at the end. Records carry their ID, so restoring the same file twice replaces them instead
 * of adding copies. Files from older versions have no IDs; those rows are matched by their content.
 */
public final class ExcelBackup {

    public static final String MEDICATIONS = "Medications";
    public static final String VITALS = "Vitals";
    public static final String DAILY = "Daily Stats";
    public static final String CYCLE = "Cycle History";
    public static final String NUTRITION = "Nutrition";
    public static final String DOSE_HISTORY = "Dose History";
    public static final String GOALS = "Goals";
    public static final String WORKOUTS = "Workouts";
    public static final String SETS = "Sets";
    public static final String ROUTINES = "Routines";
    public static final String EXERCISES = "Exercises";

    private static final String GOAL_WATER = "Water goal (ml)";
    private static final String GOAL_SLEEP = "Sleep goal (hours)";

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
    private static final Pattern MOOD = Pattern.compile("\\((\\d)\\)\\s*$|^\\s*(\\d)\\s*$");

    private ExcelBackup() {
    }

    /** Everything one backup holds. Lists are never null. */
    public static final class Data {
        public final List<Medication> meds = new ArrayList<>();
        public final List<Vital> vitals = new ArrayList<>();
        public final List<DailyHealth> days = new ArrayList<>();
        public final List<PeriodLog> periods = new ArrayList<>();
        public final List<FoodLog> food = new ArrayList<>();
        public final List<MedicationHistory> history = new ArrayList<>();
        public final List<com.vitalflow.app.data.fitness.Workout> workouts = new ArrayList<>();
        public final List<com.vitalflow.app.data.fitness.WorkoutSet> sets = new ArrayList<>();
        public final List<com.vitalflow.app.data.fitness.Routine> routines = new ArrayList<>();
        /** Exercises you created (the built-in ones aren't saved). */
        public final List<com.vitalflow.app.data.fitness.CustomExercise> exercises = new ArrayList<>();
        @Nullable
        public Integer waterGoalMl;
        @Nullable
        public Float sleepGoalHours;

        public int recordCount() {
            return meds.size() + vitals.size() + days.size() + periods.size() + food.size() + history.size()
                    + workouts.size() + sets.size() + routines.size() + exercises.size();
        }
    }

    /** How the file looks: each sheet's tab colour, and how a mood rating reads ("Good (4)"). */
    public interface Look {
        int tab(String sheet);

        String mood(int rating);
    }

    // ---------------------------------------------------------------- writing

    public static void write(Data d, XlsxWriter workbook, Look look) {
        XlsxWriter.Sheet meds = workbook.sheet(MEDICATIONS).tab(look.tab(MEDICATIONS)).row(
                "Name", "Dosage", "Type", "Time", "Frequency/Day",
                "Scheduled Days", "Start Date", "End Date", "Doctor Name",
                "Hospital Name", "Pills Left", "Times Taken Today", "Status",
                "Last Action Date", "Prescription URI (Rx)", "Dose Times", "Repeats", "ID");
        for (Medication m : d.meds) {
            meds.row(m.getName(), m.getDosage(), m.getType() != null ? m.getType() : "Pill", m.getTime(),
                    m.getFrequencyPerDay(), m.getSelectedDays(), m.getStartDate(), m.getEndDate(),
                    orEmpty(m.getDoctorName()), orEmpty(m.getHospitalName()), m.getPillsLeft(),
                    m.getTimesTakenToday(), m.getDbStatus() != null ? m.getDbStatus() : "PENDING",
                    orEmpty(m.getLastActionDate()), orEmpty(m.getPrescriptionUri()),
                    DoseSchedule.toText(DoseSchedule.forMedication(m.getDoseTimes(), m.getTime(), m.getFrequencyPerDay())),
                    orEmpty(m.getRepeatRule()), m.getId());
        }

        XlsxWriter.Sheet vitals = workbook.sheet(VITALS).tab(look.tab(VITALS))
                .row("Date", "Type", "Value", "Unit", "Context/Notes", "Tags", "Symptoms", "ID");
        for (Vital v : d.vitals) {
            String tags = orEmpty(v.getContextTags());
            String symptoms = orEmpty(v.getSymptoms());
            vitals.row(v.getDate(), v.getType(),
                    v.getValue1() + (v.getValue2() != null && !v.getValue2().isEmpty() ? "/" + v.getValue2() : ""),
                    orEmpty(v.getUnit()), (tags + " " + symptoms).trim(), tags, symptoms, v.getId());
        }

        XlsxWriter.Sheet days = workbook.sheet(DAILY).tab(look.tab(DAILY))
                .row("Date", "Steps", "Water (ml)", "Sleep", "Mood (1-5)", "Water goal (ml)",
                        "Bedtime", "Woke up", "Sleep logged by you");
        for (DailyHealth day : d.days) {
            days.row(day.getDate(), day.getStepCount(), day.getWaterIntakeMl(), orEmpty(day.getSleepDuration()),
                    day.getMoodRating() > 0 ? look.mood(day.getMoodRating()) : "", day.getWaterGoalMl(),
                    orEmpty(day.getSleepStart()), orEmpty(day.getSleepEnd()), day.isSleepByUser() ? "Yes" : "");
        }

        XlsxWriter.Sheet cycle = workbook.sheet(CYCLE).tab(look.tab(CYCLE)).row("Date", "Flow?", "Intensity", "Symptoms");
        for (PeriodLog p : d.periods) {
            cycle.row(p.date, p.isFlow ? "Yes" : "No", intensityName(p.flowIntensity), orEmpty(p.symptoms));
        }

        XlsxWriter.Sheet food = workbook.sheet(NUTRITION).tab(look.tab(NUTRITION))
                .row("Date", "Time", "Food", "Calories", "Macros", "ID");
        for (FoodLog f : d.food) {
            food.row(f.date, f.time, f.foodName, f.calories, orEmpty(f.macros), f.id);
        }

        XlsxWriter.Sheet history = workbook.sheet(DOSE_HISTORY).tab(look.tab(DOSE_HISTORY))
                .row("Date and time", "Medicine", "Action", "Medicine ID", "Entry ID");
        for (MedicationHistory h : d.history) {
            history.row(LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(h.timestamp), ZoneId.systemDefault())
                    .format(STAMP), orEmpty(h.medName), orEmpty(h.action), orEmpty(h.medId), orEmpty(h.syncId));
        }

        // Workouts (gym ones and those read from Health Connect) and their sets; weights in kg, as stored.
        XlsxWriter.Sheet workouts = workbook.sheet(WORKOUTS).tab(look.tab(WORKOUTS))
                .row("Started", "Ended", "Name", "Activity", "Source", "Note", "Routine ID", "ID");
        for (com.vitalflow.app.data.fitness.Workout w : d.workouts) {
            workouts.row(stamp(w.startedAt), w.endedAt > 0 ? stamp(w.endedAt) : "", w.name, orEmpty(w.activity),
                    w.source, orEmpty(w.note), orEmpty(w.routineId), w.id);
        }
        XlsxWriter.Sheet sets = workbook.sheet(SETS).tab(look.tab(SETS))
                .row("Workout ID", "Exercise", "Exercise ID", "Order", "Set", "Reps", "Weight (kg)", "Warm-up", "Done", "ID");
        for (com.vitalflow.app.data.fitness.WorkoutSet set : d.sets) {
            sets.row(set.workoutId, set.exerciseName, set.exerciseId, set.position, set.setIndex, set.reps, set.weightKg,
                    set.warmup ? "Yes" : "", set.done ? "Yes" : "", set.id);
        }
        // Routines keep their steps as the app stores them (JSON), so they come back exactly.
        XlsxWriter.Sheet routines = workbook.sheet(ROUTINES).tab(look.tab(ROUTINES))
                .row("Name", "Steps", "Created", "ID");
        for (com.vitalflow.app.data.fitness.Routine r : d.routines) {
            routines.row(r.name, r.steps, r.createdAt > 0 ? stamp(r.createdAt) : "", r.id);
        }
        XlsxWriter.Sheet exercises = workbook.sheet(EXERCISES).tab(look.tab(EXERCISES))
                .row("Name", "Muscle", "Equipment", "ID");
        for (com.vitalflow.app.data.fitness.CustomExercise e : d.exercises) {
            exercises.row(e.name, e.muscle, e.equipment, e.id);
        }

        XlsxWriter.Sheet goals = workbook.sheet(GOALS).tab(look.tab(GOALS)).row("Setting", "Value");
        if (d.waterGoalMl != null) goals.row(GOAL_WATER, d.waterGoalMl);
        if (d.sleepGoalHours != null) goals.row(GOAL_SLEEP, d.sleepGoalHours);
    }

    // ---------------------------------------------------------------- reading

    /** Reads every sheet it knows; bad rows are skipped, missing sheets are fine (older files). */
    public static Data read(Map<String, List<List<String>>> workbook) {
        Data d = new Data();
        for (List<String> row : rows(workbook, MEDICATIONS)) {
            Medication m = medication(row);
            if (m != null) d.meds.add(m);
        }
        for (List<String> row : rows(workbook, VITALS)) {
            Vital v = vital(row);
            if (v != null) d.vitals.add(v);
        }
        for (List<String> row : rows(workbook, DAILY)) {
            DailyHealth day = day(row);
            if (day != null) d.days.add(day);
        }
        for (List<String> row : rows(workbook, CYCLE)) {
            String date = cell(row, 0);
            if (DateKeys.parseDay(date) == null) continue;
            d.periods.add(new PeriodLog(date, cell(row, 1).equalsIgnoreCase("Yes"), intensity(cell(row, 2)), cell(row, 3)));
        }
        for (List<String> row : rows(workbook, NUTRITION)) {
            FoodLog f = food(row);
            if (f != null) d.food.add(f);
        }
        for (List<String> row : rows(workbook, DOSE_HISTORY)) {
            MedicationHistory h = history(row);
            if (h != null) d.history.add(h);
        }
        for (List<String> row : rows(workbook, WORKOUTS)) {
            com.vitalflow.app.data.fitness.Workout w = workout(row);
            if (w != null) d.workouts.add(w);
        }
        for (List<String> row : rows(workbook, SETS)) {
            com.vitalflow.app.data.fitness.WorkoutSet set = set(row);
            if (set != null) d.sets.add(set);
        }
        for (List<String> row : rows(workbook, ROUTINES)) {
            com.vitalflow.app.data.fitness.Routine r = routine(row);
            if (r != null) d.routines.add(r);
        }
        for (List<String> row : rows(workbook, EXERCISES)) {
            com.vitalflow.app.data.fitness.CustomExercise e = exercise(row);
            if (e != null) d.exercises.add(e);
        }
        for (List<String> row : rows(workbook, GOALS)) {
            String name = cell(row, 0);
            String value = cell(row, 1);
            try {
                if (GOAL_WATER.equals(name)) d.waterGoalMl = (int) Math.round(Double.parseDouble(value));
                else if (GOAL_SLEEP.equals(name)) d.sleepGoalHours = Float.parseFloat(value);
            } catch (NumberFormatException ignored) {
                // A goal typed by hand that is not a number: left as it is on the phone.
            }
        }
        return d;
    }

    @Nullable
    private static Medication medication(List<String> row) {
        String name = cell(row, 0);
        if (name.isEmpty()) return null;
        try {
            String type = cell(row, 2).isEmpty() ? "Pill" : cell(row, 2);
            String start = cell(row, 6).isEmpty() ? DateKeys.today() : cell(row, 6);
            String end = cell(row, 7).isEmpty() ? "Forever" : cell(row, 7);
            Medication m = new Medication(name, cell(row, 1), type, cell(row, 3), cell(row, 8), cell(row, 9),
                    start, end, number(cell(row, 10), 30), Math.max(1, number(cell(row, 4), 1)), cell(row, 5), cell(row, 14));
            m.setTimesTakenToday(number(cell(row, 11), 0));
            m.setDbStatus(cell(row, 12).isEmpty() ? "PENDING" : cell(row, 12));
            m.setLastActionDate(cell(row, 13));
            List<Integer> doseTimes = DoseSchedule.fromText(cell(row, 15));
            if (!doseTimes.isEmpty()) m.setDoseTimes(DoseSchedule.format(doseTimes));
            Recurrence repeat = Recurrence.parse(cell(row, 16));
            if (repeat != null) m.setRepeatRule(repeat.format());
            if (!cell(row, 17).isEmpty()) m.setId(cell(row, 17));
            return m;
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Nullable
    private static Vital vital(List<String> row) {
        String date = cell(row, 0);
        String type = cell(row, 1);
        String value = cell(row, 2);
        LocalDateTime when = stamp(date);
        if (when == null || type.isEmpty() || value.isEmpty()) return null;
        String[] parts = value.split("/", 2);
        boolean hasColumns = row.size() > 5;
        // Older files only have "Context/Notes" (tags and symptoms together): kept as tags.
        String tags = hasColumns ? cell(row, 5) : cell(row, 4);
        String symptoms = hasColumns ? cell(row, 6) : "";
        Vital v = new Vital(type, parts[0].trim(), parts.length > 1 ? parts[1].trim() : null, cell(row, 3),
                when.format(STAMP), when.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), tags, symptoms);
        if (!cell(row, 7).isEmpty()) v.setId(cell(row, 7));
        return v;
    }

    @Nullable
    private static DailyHealth day(List<String> row) {
        String date = cell(row, 0);
        if (DateKeys.parseDay(date) == null) return null;
        int goal = number(cell(row, 5), 0);
        DailyHealth day = new DailyHealth(date, number(cell(row, 2), 0), goal > 0 ? goal : Goals.DEFAULT_WATER_ML,
                number(cell(row, 1), 0), cell(row, 3), mood(cell(row, 4)));
        // Files from before these columns leave them empty.
        if (!cell(row, 6).isEmpty()) day.setSleepStart(cell(row, 6));
        if (!cell(row, 7).isEmpty()) day.setSleepEnd(cell(row, 7));
        day.setSleepByUser("Yes".equalsIgnoreCase(cell(row, 8)));
        return day;
    }

    @Nullable
    private static FoodLog food(List<String> row) {
        String date = cell(row, 0);
        String name = cell(row, 2);
        if (DateKeys.parseDay(date) == null || name.isEmpty()) return null;
        FoodLog f = new FoodLog(date, cell(row, 1), name, number(cell(row, 3), 0), cell(row, 4));
        if (!cell(row, 5).isEmpty()) f.id = cell(row, 5);
        return f;
    }

    @Nullable
    private static MedicationHistory history(List<String> row) {
        LocalDateTime when = stamp(cell(row, 0));
        String action = cell(row, 2);
        if (when == null || action.isEmpty()) return null;
        MedicationHistory h = new MedicationHistory(cell(row, 3), cell(row, 1), action);
        h.timestamp = when.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        // Files from before the column get the new id the constructor made.
        if (!cell(row, 4).isEmpty()) h.syncId = cell(row, 4);
        return h;
    }

    /** The number in a mood cell: "Good (4)" as exported, or a plain "4". 0 when there is none. */
    @Nullable
    private static com.vitalflow.app.data.fitness.Workout workout(List<String> row) {
        LocalDateTime started = stamp(cell(row, 0));
        String id = cell(row, 7);
        if (started == null || id.isEmpty() || cell(row, 2).isEmpty()) return null;
        com.vitalflow.app.data.fitness.Workout w = new com.vitalflow.app.data.fitness.Workout(id, com.vitalflow.app.data.people.Person.YOU, cell(row, 2));
        w.startedAt = millis(started);
        LocalDateTime ended = stamp(cell(row, 1));
        // A workout still going when the file was made is restored as ended where it started.
        w.endedAt = ended != null ? millis(ended) : w.startedAt;
        w.activity = cell(row, 3).isEmpty() ? null : cell(row, 3);
        w.source = com.vitalflow.app.data.fitness.Workout.SOURCE_HEALTH_CONNECT.equals(cell(row, 4))
                ? com.vitalflow.app.data.fitness.Workout.SOURCE_HEALTH_CONNECT : com.vitalflow.app.data.fitness.Workout.SOURCE_APP;
        w.note = cell(row, 5).isEmpty() ? null : cell(row, 5);
        w.routineId = cell(row, 6).isEmpty() ? null : cell(row, 6);
        return w;
    }

    @Nullable
    private static com.vitalflow.app.data.fitness.Routine routine(List<String> row) {
        String id = cell(row, 3);
        if (id.isEmpty() || cell(row, 0).isEmpty()) return null;
        com.vitalflow.app.data.fitness.Routine r = new com.vitalflow.app.data.fitness.Routine(id,
                com.vitalflow.app.data.people.Person.YOU, cell(row, 0));
        r.steps = cell(row, 1);
        LocalDateTime created = stamp(cell(row, 2));
        r.createdAt = created != null ? millis(created) : 0;
        return r;
    }

    @Nullable
    private static com.vitalflow.app.data.fitness.CustomExercise exercise(List<String> row) {
        String id = cell(row, 3);
        if (id.isEmpty() || cell(row, 0).isEmpty()) return null;
        com.vitalflow.app.data.fitness.CustomExercise e = new com.vitalflow.app.data.fitness.CustomExercise(id,
                cell(row, 0), cell(row, 1).isEmpty() ? "Other" : cell(row, 1));
        e.equipment = cell(row, 2).isEmpty() ? "Other" : cell(row, 2);
        return e;
    }

    @Nullable
    private static com.vitalflow.app.data.fitness.WorkoutSet set(List<String> row) {
        String id = cell(row, 9);
        if (id.isEmpty() || cell(row, 0).isEmpty() || cell(row, 2).isEmpty()) return null;
        com.vitalflow.app.data.fitness.WorkoutSet set = new com.vitalflow.app.data.fitness.WorkoutSet(id, cell(row, 0),
                com.vitalflow.app.data.people.Person.YOU, cell(row, 2), cell(row, 1));
        set.position = number(cell(row, 3), 0);
        set.setIndex = number(cell(row, 4), 1);
        set.reps = number(cell(row, 5), 0);
        try {
            set.weightKg = Math.max(0, Double.parseDouble(cell(row, 6)));
        } catch (NumberFormatException e) {
            set.weightKg = 0;
        }
        set.warmup = "Yes".equalsIgnoreCase(cell(row, 7));
        set.done = "Yes".equalsIgnoreCase(cell(row, 8));
        return set;
    }

    private static String stamp(long millis) {
        return LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), ZoneId.systemDefault()).format(STAMP);
    }

    private static long millis(LocalDateTime time) {
        return time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    static int mood(String cell) {
        Matcher m = MOOD.matcher(cell);
        if (!m.find()) return 0;
        int rating = Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2));
        return rating >= 1 && rating <= 5 ? rating : 0;
    }

    @Nullable
    private static LocalDateTime stamp(String text) {
        try {
            return LocalDateTime.parse(text.trim(), STAMP);
        } catch (DateTimeParseException e) {
            try {
                return LocalDateTime.parse(text.trim() + ":00", STAMP);
            } catch (DateTimeParseException e2) {
                LocalDate day = DateKeys.parseDay(text.trim());
                return day == null ? null : day.atStartOfDay();
            }
        }
    }

    private static String intensityName(int intensity) {
        if (intensity == 1) return "Light";
        if (intensity == 2) return "Medium";
        if (intensity == 3) return "Heavy";
        return "-";
    }

    private static int intensity(String name) {
        if (name.equalsIgnoreCase("Light")) return 1;
        if (name.equalsIgnoreCase("Medium")) return 2;
        if (name.equalsIgnoreCase("Heavy")) return 3;
        return 0;
    }

    /** The data rows of a sheet (its first row is the header); none if the sheet is missing. */
    private static List<List<String>> rows(Map<String, List<List<String>>> workbook, String sheet) {
        List<List<String>> all = workbook.get(sheet);
        List<List<String>> out = new ArrayList<>();
        if (all == null) return out;
        for (int i = 1; i < all.size(); i++) {
            if (!all.get(i).isEmpty()) out.add(all.get(i));
        }
        return out;
    }

    private static String cell(List<String> row, int column) {
        String value = column < row.size() ? row.get(column) : null;
        return value == null ? "" : value.trim();
    }

    /** The whole number in a cell ("30", "30.0", "2 times"), or {@code fallback}. */
    private static int number(String cell, int fallback) {
        try {
            return (int) Math.round(Double.parseDouble(cell));
        } catch (NumberFormatException e) {
            String digits = cell.replaceAll("[^0-9]", "");
            return digits.isEmpty() ? fallback : Integer.parseInt(digits);
        }
    }

    private static String orEmpty(@Nullable String s) {
        return s == null ? "" : s;
    }
}
