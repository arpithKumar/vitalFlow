package com.vitalflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import com.google.firebase.firestore.Exclude;

@Entity(tableName = "period_logs")
public class PeriodLog {
    // FIX: Make date the Primary Key so we don't get duplicates
    @PrimaryKey
    @NonNull
    public String date;       // Format: YYYY-MM-DD

    public boolean isFlow;    // True if period flow exists
    public int flowIntensity; // 1=Light, 2=Medium, 3=Heavy
    public String symptoms;   // "Cramps,Headache,Bloating"
    /** When this record last changed on a phone (ms since 1970); the newer change wins when syncing. */
    @ColumnInfo(defaultValue = "0")
    public long updatedAt;
    /** This phone changed the record and has not uploaded it yet. Never uploaded itself. */
    @Exclude
    @ColumnInfo(defaultValue = "0")
    public boolean pendingSync;

    /** Used by Firestore when it restores a record; the values then arrive through the public fields. */
    @Ignore
    public PeriodLog() {
        this.date = "";
    }

    public PeriodLog(@NonNull String date, boolean isFlow, int flowIntensity, String symptoms) {
        this.date = date;
        this.isFlow = isFlow;
        this.flowIntensity = flowIntensity;
        this.symptoms = symptoms;
    }
}