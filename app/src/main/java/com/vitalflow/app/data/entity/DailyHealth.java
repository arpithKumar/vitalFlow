package com.vitalflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import com.google.firebase.firestore.Exclude;

@Entity(tableName = "daily_health")
public class DailyHealth {
    @PrimaryKey
    @NonNull
    private String date; // Format: "yyyy-MM-dd"

    private int waterIntakeMl;
    private int waterGoalMl;
    private int stepCount;
    private String sleepDuration; // e.g. "7h 30m"
    private int moodRating; // 1-5
    /** When this record last changed on a phone (ms since 1970); the newer change wins when syncing. */
    @ColumnInfo(defaultValue = "0")
    private long updatedAt;
    /** This phone changed the record and has not uploaded it yet. Never uploaded itself. */
    @ColumnInfo(defaultValue = "0")
    private boolean pendingSync;

    /** Used by Firestore when it restores a record; the values then arrive through the setters. */
    @Ignore
    public DailyHealth() {
        this.date = "";
    }

    public DailyHealth(@NonNull String date, int waterIntakeMl, int waterGoalMl, int stepCount, String sleepDuration, int moodRating) {
        this.date = date;
        this.waterIntakeMl = waterIntakeMl;
        this.waterGoalMl = waterGoalMl;
        this.stepCount = stepCount;
        this.sleepDuration = sleepDuration;
        this.moodRating = moodRating;
    }

    // Getters and Setters
    @NonNull
    public String getDate() {
        return date;
    }

    public void setDate(@NonNull String date) {
        this.date = date;
    }

    public int getWaterIntakeMl() {
        return waterIntakeMl;
    }

    public void setWaterIntakeMl(int waterIntakeMl) {
        this.waterIntakeMl = waterIntakeMl;
    }

    public int getWaterGoalMl() {
        return waterGoalMl;
    }

    public void setWaterGoalMl(int waterGoalMl) {
        this.waterGoalMl = waterGoalMl;
    }

    public int getStepCount() {
        return stepCount;
    }

    public void setStepCount(int stepCount) {
        this.stepCount = stepCount;
    }

    public String getSleepDuration() {
        return sleepDuration;
    }

    public void setSleepDuration(String sleepDuration) {
        this.sleepDuration = sleepDuration;
    }

    public int getMoodRating() {
        return moodRating;
    }

    public void setMoodRating(int moodRating) {
        this.moodRating = moodRating;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Exclude
    public boolean isPendingSync() {
        return pendingSync;
    }

    @Exclude
    public void setPendingSync(boolean pendingSync) {
        this.pendingSync = pendingSync;
    }
}
