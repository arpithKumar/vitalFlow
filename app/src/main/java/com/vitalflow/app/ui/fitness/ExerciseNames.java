package com.vitalflow.app.ui.fitness;

import android.content.Context;

import androidx.annotation.Nullable;

import com.vitalflow.app.R;
import com.vitalflow.app.data.fitness.CustomExercise;
import com.vitalflow.app.data.fitness.ExerciseLibrary;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Names of exercises as shown: built-in ones from strings (same order as ExerciseLibrary.ALL), your
 * own as typed. What a set stores is its English name; this is only for display.
 */
public final class ExerciseNames {

    /** One exercise in the picker. */
    public record Item(String id, String name, String muscle, String equipment, boolean custom) {
    }

    private final String[] builtIn;
    private final String[] muscles;
    private final String[] equipment;
    private final Map<String, CustomExercise> custom = new HashMap<>();

    public ExerciseNames(Context context, @Nullable List<CustomExercise> yours) {
        builtIn = context.getResources().getStringArray(R.array.fitness_exercise_names);
        muscles = context.getResources().getStringArray(R.array.fitness_muscles);
        equipment = context.getResources().getStringArray(R.array.fitness_equipment);
        if (yours != null) for (CustomExercise e : yours) custom.put(e.id, e);
    }

    /** The shown name, or {@code fallback} (the name kept with a set) for one deleted since. */
    public String name(String id, String fallback) {
        int i = ExerciseLibrary.indexOf(id);
        if (i >= 0 && i < builtIn.length) return builtIn[i];
        CustomExercise e = custom.get(id);
        return e != null ? e.name : fallback;
    }

    /** The English name that is stored with a set. */
    public String stored(String id, String fallback) {
        ExerciseLibrary.Exercise e = ExerciseLibrary.find(id);
        if (e != null) return e.name();
        CustomExercise c = custom.get(id);
        return c != null ? c.name : fallback;
    }

    public String muscleLabel(String muscle) {
        int i = ExerciseLibrary.MUSCLES.indexOf(muscle);
        return i >= 0 && i < muscles.length ? muscles[i] : muscle;
    }

    public String equipmentLabel(String value) {
        int i = ExerciseLibrary.EQUIPMENT.indexOf(value);
        return i >= 0 && i < equipment.length ? equipment[i] : value;
    }

    /** Every exercise: yours first, then the built-in ones. */
    public List<Item> all() {
        List<Item> out = new ArrayList<>();
        for (CustomExercise e : custom.values()) out.add(new Item(e.id, e.name, e.muscle, e.equipment, true));
        out.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        for (int i = 0; i < ExerciseLibrary.ALL.size(); i++) {
            ExerciseLibrary.Exercise e = ExerciseLibrary.ALL.get(i);
            out.add(new Item(e.id(), i < builtIn.length ? builtIn[i] : e.name(), e.muscle(), e.equipment(), false));
        }
        return out;
    }

    @Nullable
    public Item item(String id) {
        for (Item i : all()) if (i.id().equals(id)) return i;
        return null;
    }

    @Nullable private java.util.Map<String, String> muscleById;

    /** The stored muscle group of an exercise, or null for one deleted since. */
    @Nullable
    public String muscleOf(String id) {
        if (muscleById == null) {
            muscleById = new java.util.HashMap<>();
            for (Item i : all()) muscleById.put(i.id(), i.muscle());
        }
        return muscleById.get(id);
    }
}
