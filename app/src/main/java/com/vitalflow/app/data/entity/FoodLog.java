package com.vitalflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import com.google.firebase.firestore.Exclude;

import java.util.UUID;

@Entity(tableName = "food_logs", indices = {@Index("date")})
public class FoodLog {
    @PrimaryKey
    @NonNull
    public String id;

    public String date; // Format: YYYY-MM-DD
    public String time; // Format: HH:MM
    public String foodName;
    public int calories;
    public String macros; // e.g., "P: 30g, C: 45g, F: 10g"
    /** When this record last changed on a phone (ms since 1970); the newer change wins when syncing. */
    @ColumnInfo(defaultValue = "0")
    public long updatedAt;
    /** This phone changed the record and has not uploaded it yet. Never uploaded itself. */
    @Exclude
    @ColumnInfo(defaultValue = "0")
    public boolean pendingSync;

    @Ignore
    public FoodLog() {
    }

    public FoodLog(String date, String time, String foodName, int calories, String macros) {
        this.id = UUID.randomUUID().toString();
        this.date = date;
        this.time = time;
        this.foodName = foodName;
        this.calories = calories;
        this.macros = macros;
    }
}