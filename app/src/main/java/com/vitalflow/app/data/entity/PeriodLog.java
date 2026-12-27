package com.vitalflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;

import com.google.firebase.firestore.Exclude;

@Entity(tableName = "period_logs", primaryKeys = {"personId", "date"})
public class PeriodLog {
    /** Whose record this is: empty for you, else a {@link com.vitalflow.app.data.people.Person} id. */
    @NonNull
    @ColumnInfo(defaultValue = "")
    public String personId = "";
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