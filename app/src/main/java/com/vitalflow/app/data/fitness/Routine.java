package com.vitalflow.app.data.fitness;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import com.google.firebase.firestore.Exclude;

import java.util.UUID;

/**
 * A saved set of exercises to start a workout from ("Push", "Legs"). The exercises, with sets × reps
 * and rest, are kept as text in {@link #steps} ({@link RoutineStep#encode}).
 */
@Entity(tableName = "routines", indices = {@Index("personId")})
public class Routine {

    @PrimaryKey
    @NonNull
    public String id;
    @NonNull
    @ColumnInfo(defaultValue = "")
    public String personId = "";
    @NonNull
    public String name;
    @NonNull
    @ColumnInfo(defaultValue = "")
    public String steps = "";
    @ColumnInfo(defaultValue = "0")
    public long createdAt;
    @ColumnInfo(defaultValue = "0")
    public long updatedAt;
    @Exclude
    @ColumnInfo(defaultValue = "0")
    public boolean pendingSync;

    /** Used by Firestore when it restores a record. */
    @Ignore
    public Routine() {
        this("", "", "");
    }

    public Routine(@NonNull String id, @NonNull String personId, @NonNull String name) {
        this.id = id;
        this.personId = personId;
        this.name = name;
    }

    public static Routine create(String personId, String name, long now) {
        Routine r = new Routine(UUID.randomUUID().toString(), personId, name.trim());
        r.createdAt = now;
        return r;
    }
}
