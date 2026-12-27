package com.vitalflow.app.data.fitness;

import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;

import java.util.ArrayList;
import java.util.List;

/** One exercise in a routine: sets × reps and the rest after each set. */
public record RoutineStep(String exerciseId, String exerciseName, int sets, int reps, int restSeconds) {

    private static final Gson GSON = new Gson();

    public static String encode(List<RoutineStep> steps) {
        return GSON.toJson(steps);
    }

    /** The steps saved in a routine; nothing for empty or broken text. */
    public static List<RoutineStep> decode(@Nullable String text) {
        List<RoutineStep> out = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) return out;
        try {
            List<RoutineStep> read = GSON.fromJson(text, new TypeToken<List<RoutineStep>>() { }.getType());
            if (read == null) return out;
            for (RoutineStep s : read) {
                if (s != null && s.exerciseId() != null && s.exerciseName() != null) out.add(s);
            }
        } catch (JsonParseException | IllegalStateException e) {
            return out;
        }
        return out;
    }
}
