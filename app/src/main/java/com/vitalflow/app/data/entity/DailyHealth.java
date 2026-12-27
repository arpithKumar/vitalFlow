package com.vitalflow.app.data.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;

import com.google.firebase.firestore.Exclude;

@Entity(tableName = "daily_health", primaryKeys = {"personId", "date"})
public class DailyHealth {
    /** Whose record this is: empty for you, else a {@link com.vitalflow.app.data.people.Person} id. */
    @NonNull
    @ColumnInfo(defaultValue = "")
    private String personId = "";
    @NonNull
    private String date; // Format: "yyyy-MM-dd"

    private int waterIntakeMl;
    private int waterGoalMl;
    private int stepCount;
    private String sleepDuration; // e.g. "7h 30m"
    private int moodRating; // 1-5
    /** When the person went to bed and woke up ("23:15", "06:35"), for a night they logged themselves. */
    @Nullable
    private String sleepStart;
    @Nullable
    private String sleepEnd;
    /** The night was logged or edited by the person; Health Connect then leaves it alone. */
    @ColumnInfo(defaultValue = "0")
    private boolean sleepByUser;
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

    @Nullable
    public String getSleepStart() {
        return sleepStart;
    }

    public void setSleepStart(@Nullable String sleepStart) {
        this.sleepStart = sleepStart;
    }

    @Nullable
    public String getSleepEnd() {
        return sleepEnd;
    }

    public void setSleepEnd(@Nullable String sleepEnd) {
        this.sleepEnd = sleepEnd;
    }

    public boolean isSleepByUser() {
        return sleepByUser;
    }

    public void setSleepByUser(boolean sleepByUser) {
        this.sleepByUser = sleepByUser;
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

    @NonNull
    public String getPersonId() {
        return personId;
    }

    public void setPersonId(@Nullable String personId) {
        this.personId = personId == null ? "" : personId;
    }
}
