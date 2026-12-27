package com.vitalflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import com.google.firebase.firestore.Exclude;

import java.util.UUID;

/**
 * Audit log entry for a single medication event (TAKEN or SKIPPED).
 * Populated every time the user marks a dose or the action is triggered from a notification.
 *
 * <p>DB version 10 — see {@link com.vitalflow.app.data.Migrations#MIGRATION_9_10}. Backed up to
 * the cloud since version 14 ({@link com.vitalflow.app.data.Migrations#MIGRATION_13_14}).
 */
@Entity(tableName = "medication_history",
        indices = {@Index("medId"), @Index("timestamp"), @Index(value = "syncId", unique = true)})
public class MedicationHistory {

    /** This phone's row number; never uploaded (another phone numbers its rows itself). */
    @Exclude
    @PrimaryKey(autoGenerate = true)
    public int id;

    /** The entry's id in the backup, the same on every phone. */
    @NonNull
    @ColumnInfo(defaultValue = "")
    public String syncId = "";

    public String medId;
    public String medName;
    /** "TAKEN" or "SKIPPED" */
    public String action;
    /** Whose record this is: empty for you, else a {@link com.vitalflow.app.data.people.Person} id. */
    @NonNull
    @ColumnInfo(defaultValue = "")
    public String personId = "";
    /** Unix epoch millis — use {@link java.text.SimpleDateFormat} for display. */
    public long timestamp;

    /** When this entry last changed on a phone (ms since 1970); the newer change wins when syncing. */
    @ColumnInfo(defaultValue = "0")
    public long updatedAt;

    /** This phone added the entry and has not uploaded it yet. Never uploaded itself. */
    @Exclude
    @ColumnInfo(defaultValue = "0")
    public boolean pendingSync;

    public MedicationHistory() {}

    @Ignore
    public MedicationHistory(String medId, String medName, String action) {
        this.medId     = medId;
        this.medName   = medName;
        this.action    = action;
        this.timestamp = System.currentTimeMillis();
        this.syncId    = UUID.randomUUID().toString();
    }
}
