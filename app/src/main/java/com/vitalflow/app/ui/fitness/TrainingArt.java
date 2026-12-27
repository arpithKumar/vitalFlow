package com.vitalflow.app.ui.fitness;

import android.content.Context;
import android.content.res.ColorStateList;
import android.widget.ImageView;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;

import com.vitalflow.app.R;
import com.vitalflow.app.data.fitness.Routine;
import com.vitalflow.app.data.fitness.RoutineStep;
import com.vitalflow.app.data.fitness.TrainingKind;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.data.fitness.WorkoutSet;

import java.util.ArrayList;
import java.util.List;

/**
 * The drawn tiles that stand in for photos (owner, 27 Dec 2026): a colour wash and an icon per kind
 * of training. Strength green, cardio amber, mobility blue.
 */
public final class TrainingArt {

    private TrainingArt() {
    }

    @ColorRes
    public static int hue(TrainingKind kind) {
        return switch (kind) {
            case CARDIO -> R.color.lumen_hue_amber;
            case MOBILITY -> R.color.lumen_hue_blue;
            default -> R.color.lumen_hue_green;
        };
    }

    @ColorRes
    public static int wash(TrainingKind kind) {
        return switch (kind) {
            case CARDIO -> R.color.lumen_wash_amber;
            case MOBILITY -> R.color.lumen_wash_blue;
            default -> R.color.lumen_wash_green;
        };
    }

    @DrawableRes
    public static int icon(TrainingKind kind) {
        return switch (kind) {
            case CARDIO -> R.drawable.ic_tb_run;
            case MOBILITY -> R.drawable.ic_tb_yoga;
            default -> R.drawable.ic_tb_barbell;
        };
    }

    @StringRes
    public static int label(TrainingKind kind) {
        return switch (kind) {
            case CARDIO -> R.string.fitness_kind_cardio;
            case MOBILITY -> R.string.fitness_kind_mobility;
            default -> R.string.fitness_kind_strength;
        };
    }

    public static TrainingKind of(Routine routine, ExerciseNames names) {
        return TrainingKind.ofRoutine(RoutineStep.decode(routine.steps), id -> muscle(names, id));
    }

    /** A Health Connect workout by its activity; yours by the sets in it. */
    public static TrainingKind of(Workout w, List<WorkoutSet> allSets, ExerciseNames names) {
        if (w.fromHealthConnect()) return TrainingKind.ofActivity(w.activity);
        List<RoutineStep> steps = new ArrayList<>();
        for (WorkoutSet s : allSets) {
            if (s.workoutId.equals(w.id)) steps.add(new RoutineStep(s.exerciseId, s.exerciseName, 1, s.reps, 0));
        }
        return TrainingKind.ofRoutine(steps, id -> muscle(names, id));
    }

    private static String muscle(ExerciseNames names, String id) {
        return names.muscleOf(id);
    }

    /** Paints a tile: wash behind, icon in the hue. A Health Connect workout keeps its activity icon. */
    public static void paint(ImageView icon, android.view.View tile, TrainingKind kind, @DrawableRes int iconRes) {
        Context c = icon.getContext();
        icon.setImageResource(iconRes != 0 ? iconRes : icon(kind));
        icon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(c, hue(kind))));
        tile.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(c, wash(kind))));
    }
}
