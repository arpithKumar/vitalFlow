package com.vitalflow.app.data.fitness;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import com.google.firebase.firestore.Exclude;

import java.util.UUID;

/** One set in a gym workout. Weight is always kept in kg (shown in kg or lb, utils/Units). */
@Entity(tableName = "workout_sets", indices = {@Index("workoutId"), @Index("exerciseId"), @Index("personId")})
public class WorkoutSet {

    @PrimaryKey
    @NonNull
    public String id;
    @NonNull
    public String workoutId;
    /** Whose set ('' = yours); the same as its workout's. */
    @NonNull
    @ColumnInfo(defaultValue = "")
    public String personId = "";
    /** A built-in id ("b:squat") or one of your own exercises. */
    @NonNull
    public String exerciseId;
    /** The exercise's name when it was done (kept if the exercise is renamed or deleted). */
    @NonNull
    public String exerciseName;
    /** Where the exercise sits in the workout (0, 1, …) and which set it is (0, 1, …). */
    public int position;
    public int setIndex;
    public int reps;
    public double weightKg;
    /** A warm-up set never counts toward bests or totals. */
    public boolean warmup;
    /** Ticked: done. Unticked sets are what's planned (pre-filled from last time). */
    public boolean done;
    @ColumnInfo(defaultValue = "0")
    public long updatedAt;
    @Exclude
    @ColumnInfo(defaultValue = "0")
    public boolean pendingSync;

    /** Used by Firestore when it restores a record. */
    @Ignore
    public WorkoutSet() {
        this("", "", "", "", "");
    }

    public WorkoutSet(@NonNull String id, @NonNull String workoutId, @NonNull String personId,
                      @NonNull String exerciseId, @NonNull String exerciseName) {
        this.id = id;
        this.workoutId = workoutId;
        this.personId = personId;
        this.exerciseId = exerciseId;
        this.exerciseName = exerciseName;
    }

    public static WorkoutSet plan(Workout workout, String exerciseId, String exerciseName, int position, int setIndex,
                                  int reps, double weightKg) {
        WorkoutSet s = new WorkoutSet(UUID.randomUUID().toString(), workout.id, workout.personId, exerciseId, exerciseName);
        s.position = position;
        s.setIndex = setIndex;
        s.reps = reps;
        s.weightKg = weightKg;
        return s;
    }

    /** Counts toward bests and totals. */
    @Exclude
    public boolean counts() {
        return done && !warmup && reps > 0;
    }

    @Exclude
    public double volumeKg() {
        return counts() ? reps * weightKg : 0;
    }
}
