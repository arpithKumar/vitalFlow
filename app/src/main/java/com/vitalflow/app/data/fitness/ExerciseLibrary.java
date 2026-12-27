package com.vitalflow.app.data.fitness;

import java.util.Arrays;
import java.util.List;

/**
 * The exercises built into VitalFlow (ids "b:&lt;key&gt;", never renamed: sets refer to them). Names are
 * shown from {@code R.array.fitness_exercise_names} (same order); the English name is what's stored.
 */
public final class ExerciseLibrary {

    /** Muscle groups, stored by these English names (the picker's chips, in order). */
    public static final List<String> MUSCLES = Arrays.asList("Chest", "Back", "Legs", "Shoulders", "Arms", "Core", "Cardio", "Mobility");
    public static final List<String> EQUIPMENT = Arrays.asList("Barbell", "Dumbbell", "Machine", "Cable", "Body weight", "Kettlebell", "Other");

    public record Exercise(String id, String name, String muscle, String equipment) {
    }

    public static final List<Exercise> ALL = Arrays.asList(
            new Exercise("b:bench_press", "Bench press", "Chest", "Barbell"),
            new Exercise("b:incline_bench", "Incline bench press", "Chest", "Barbell"),
            new Exercise("b:db_bench", "Dumbbell bench press", "Chest", "Dumbbell"),
            new Exercise("b:incline_db_press", "Incline dumbbell press", "Chest", "Dumbbell"),
            new Exercise("b:db_fly", "Dumbbell fly", "Chest", "Dumbbell"),
            new Exercise("b:cable_fly", "Cable fly", "Chest", "Cable"),
            new Exercise("b:chest_press", "Chest press machine", "Chest", "Machine"),
            new Exercise("b:push_up", "Push-up", "Chest", "Body weight"),
            new Exercise("b:dips", "Dips", "Chest", "Body weight"),
            new Exercise("b:deadlift", "Deadlift", "Back", "Barbell"),
            new Exercise("b:barbell_row", "Barbell row", "Back", "Barbell"),
            new Exercise("b:db_row", "Dumbbell row", "Back", "Dumbbell"),
            new Exercise("b:pull_up", "Pull-up", "Back", "Body weight"),
            new Exercise("b:chin_up", "Chin-up", "Back", "Body weight"),
            new Exercise("b:lat_pulldown", "Lat pulldown", "Back", "Cable"),
            new Exercise("b:seated_row", "Seated cable row", "Back", "Cable"),
            new Exercise("b:tbar_row", "T-bar row", "Back", "Barbell"),
            new Exercise("b:back_extension", "Back extension", "Back", "Body weight"),
            new Exercise("b:face_pull", "Face pull", "Back", "Cable"),
            new Exercise("b:squat", "Squat", "Legs", "Barbell"),
            new Exercise("b:front_squat", "Front squat", "Legs", "Barbell"),
            new Exercise("b:goblet_squat", "Goblet squat", "Legs", "Dumbbell"),
            new Exercise("b:leg_press", "Leg press", "Legs", "Machine"),
            new Exercise("b:rdl", "Romanian deadlift", "Legs", "Barbell"),
            new Exercise("b:lunge", "Walking lunges", "Legs", "Dumbbell"),
            new Exercise("b:split_squat", "Bulgarian split squat", "Legs", "Dumbbell"),
            new Exercise("b:leg_extension", "Leg extension", "Legs", "Machine"),
            new Exercise("b:leg_curl", "Leg curl", "Legs", "Machine"),
            new Exercise("b:hip_thrust", "Hip thrust", "Legs", "Barbell"),
            new Exercise("b:calf_raise", "Calf raise", "Legs", "Machine"),
            new Exercise("b:step_up", "Step-up", "Legs", "Dumbbell"),
            new Exercise("b:ohp", "Overhead press", "Shoulders", "Barbell"),
            new Exercise("b:db_shoulder_press", "Dumbbell shoulder press", "Shoulders", "Dumbbell"),
            new Exercise("b:shoulder_press", "Shoulder press machine", "Shoulders", "Machine"),
            new Exercise("b:lateral_raise", "Lateral raise", "Shoulders", "Dumbbell"),
            new Exercise("b:front_raise", "Front raise", "Shoulders", "Dumbbell"),
            new Exercise("b:rear_delt_fly", "Rear delt fly", "Shoulders", "Dumbbell"),
            new Exercise("b:upright_row", "Upright row", "Shoulders", "Barbell"),
            new Exercise("b:shrug", "Shrug", "Shoulders", "Dumbbell"),
            new Exercise("b:barbell_curl", "Barbell curl", "Arms", "Barbell"),
            new Exercise("b:db_curl", "Dumbbell curl", "Arms", "Dumbbell"),
            new Exercise("b:hammer_curl", "Hammer curl", "Arms", "Dumbbell"),
            new Exercise("b:cable_curl", "Cable curl", "Arms", "Cable"),
            new Exercise("b:tricep_pushdown", "Triceps pushdown", "Arms", "Cable"),
            new Exercise("b:skull_crusher", "Skull crusher", "Arms", "Barbell"),
            new Exercise("b:overhead_extension", "Overhead triceps extension", "Arms", "Dumbbell"),
            new Exercise("b:close_grip_bench", "Close-grip bench press", "Arms", "Barbell"),
            new Exercise("b:plank", "Plank", "Core", "Body weight"),
            new Exercise("b:crunch", "Crunch", "Core", "Body weight"),
            new Exercise("b:hanging_leg_raise", "Hanging leg raise", "Core", "Body weight"),
            new Exercise("b:cable_crunch", "Cable crunch", "Core", "Cable"),
            new Exercise("b:russian_twist", "Russian twist", "Core", "Body weight"),
            new Exercise("b:ab_wheel", "Ab wheel rollout", "Core", "Body weight"),
            new Exercise("b:side_plank", "Side plank", "Core", "Body weight"),
            new Exercise("b:treadmill", "Treadmill", "Cardio", "Machine"),
            new Exercise("b:bike", "Exercise bike", "Cardio", "Machine"),
            new Exercise("b:rower", "Rowing machine", "Cardio", "Machine"),
            new Exercise("b:elliptical", "Elliptical", "Cardio", "Machine"),
            new Exercise("b:jump_rope", "Jump rope", "Cardio", "Other"),
            new Exercise("b:burpee", "Burpees", "Cardio", "Body weight"),
            new Exercise("b:kettlebell_swing", "Kettlebell swing", "Cardio", "Kettlebell"),
            new Exercise("b:cat_cow", "Cat-cow", "Mobility", "Body weight"),
            new Exercise("b:hip_flexor_stretch", "Hip flexor stretch", "Mobility", "Body weight"),
            new Exercise("b:hamstring_stretch", "Hamstring stretch", "Mobility", "Body weight"),
            new Exercise("b:worlds_greatest_stretch", "World's greatest stretch", "Mobility", "Body weight"),
            new Exercise("b:thoracic_rotation", "Thoracic rotation", "Mobility", "Body weight"),
            new Exercise("b:childs_pose", "Child's pose", "Mobility", "Body weight"));

    private ExerciseLibrary() {
    }

    public static Exercise find(String id) {
        for (Exercise e : ALL) if (e.id().equals(id)) return e;
        return null;
    }

    /** Where a built-in exercise sits in ALL (and in the names array), or -1. */
    public static int indexOf(String id) {
        for (int i = 0; i < ALL.size(); i++) if (ALL.get(i).id().equals(id)) return i;
        return -1;
    }
}
