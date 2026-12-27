package com.vitalflow.app.data.fitness;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import com.google.firebase.firestore.Exclude;

import java.util.UUID;

/**
 * An exercise you created ("Hip thrust"). Shared by everyone on this phone, like the built-in ones
 * ({@link ExerciseLibrary}). Muscle and equipment are stored by their English names.
 */
@Entity(tableName = "exercises")
public class CustomExercise {

    @PrimaryKey
    @NonNull
    public String id;
    @NonNull
    public String name;
    @NonNull
    public String muscle;
    @NonNull
    @ColumnInfo(defaultValue = "Other")
    public String equipment = "Other";
    @ColumnInfo(defaultValue = "0")
    public long updatedAt;
    @Exclude
    @ColumnInfo(defaultValue = "0")
    public boolean pendingSync;

    /** Used by Firestore when it restores a record. */
    @Ignore
    public CustomExercise() {
        this("", "", "Other");
    }

    public CustomExercise(@NonNull String id, @NonNull String name, @NonNull String muscle) {
        this.id = id;
        this.name = name;
        this.muscle = muscle;
    }

    public static CustomExercise create(String name, String muscle, String equipment) {
        CustomExercise e = new CustomExercise("c:" + UUID.randomUUID(), name.trim(), muscle);
        e.equipment = equipment;
        return e;
    }
}
