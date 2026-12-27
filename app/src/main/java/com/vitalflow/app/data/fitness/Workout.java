package com.vitalflow.app.data.fitness;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import com.google.firebase.firestore.Exclude;

import java.util.UUID;

/**
 * One workout: a gym session logged in the app (its sets are {@link WorkoutSet}s), or an activity read
 * from Health Connect (id "hc:&lt;record id&gt;", read-only). A gym workout still going has
 * {@code endedAt == 0}, so it survives the app being closed.
 */
@Entity(tableName = "workouts", indices = {@Index("personId"), @Index("startedAt")})
public class Workout {

    public static final String SOURCE_APP = "app";
    public static final String SOURCE_HEALTH_CONNECT = "hc";

    @PrimaryKey
    @NonNull
    public String id;
    /** Whose workout ('' = yours). */
    @NonNull
    @ColumnInfo(defaultValue = "")
    public String personId = "";
    /** The routine it was started from, if any. */
    @Nullable
    public String routineId;
    /** "Legs", "Empty workout", or the activity from Health Connect ("Run"). */
    @NonNull
    public String name;
    public long startedAt;
    /** 0 while the workout is still going. */
    public long endedAt;
    @Nullable
    public String note;
    @NonNull
    @ColumnInfo(defaultValue = SOURCE_APP)
    public String source = SOURCE_APP;
    /** Health Connect activities: the exercise type (English name, e.g. "Running"); null for gym workouts. */
    @Nullable
    public String activity;
    /** Health Connect activities: distance in metres when known, else 0. */
    public double distanceM;
    @ColumnInfo(defaultValue = "0")
    public long updatedAt;
    @Exclude
    @ColumnInfo(defaultValue = "0")
    public boolean pendingSync;

    /** Used by Firestore when it restores a record. */
    @Ignore
    public Workout() {
        this("", "", "");
    }

    public Workout(@NonNull String id, @NonNull String personId, @NonNull String name) {
        this.id = id;
        this.personId = personId;
        this.name = name;
    }

    public static Workout start(String personId, String name, @Nullable String routineId, long now) {
        Workout w = new Workout(UUID.randomUUID().toString(), personId, name);
        w.routineId = routineId;
        w.startedAt = now;
        return w;
    }

    @Exclude
    public boolean isGoing() {
        return endedAt == 0 && SOURCE_APP.equals(source);
    }

    @Exclude
    public boolean fromHealthConnect() {
        return SOURCE_HEALTH_CONNECT.equals(source);
    }

    /** Minutes trained (0 while still going). */
    @Exclude
    public long minutes() {
        return endedAt > startedAt ? (endedAt - startedAt) / 60_000L : 0;
    }
}
