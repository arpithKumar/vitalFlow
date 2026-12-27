package com.vitalflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;

/**
 * A record deleted on this phone that the next sync still has to delete in the cloud (as a deletion
 * marker, so other phones delete it too). Not synced itself; removed once uploaded.
 */
@Entity(tableName = "sync_deletions", primaryKeys = {"collection", "docId"})
public class SyncDeletion {

    public static final String MEDICATIONS = "medications";
    public static final String VITALS = "vitals";
    public static final String DAILY_HEALTH = "daily_health";
    public static final String PERIOD_LOGS = "period_logs";
    public static final String FOOD_LOGS = "food_logs";
    public static final String MEDICATION_HISTORY = "medication_history";
    public static final String PEOPLE = "people";
    public static final String WORKOUTS = "workouts";
    public static final String WORKOUT_SETS = "workout_sets";
    public static final String ROUTINES = "routines";
    public static final String EXERCISES = "exercises";

    /** The cloud collection: "medications", "vitals", "daily_health", "period_logs", "food_logs" or "medication_history". */
    @NonNull
    public String collection;
    @NonNull
    public String docId;
    public long deletedAt;

    public SyncDeletion(@NonNull String collection, @NonNull String docId, long deletedAt) {
        this.collection = collection;
        this.docId = docId;
        this.deletedAt = deletedAt;
    }
}
