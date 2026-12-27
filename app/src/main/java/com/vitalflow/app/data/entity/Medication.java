package com.vitalflow.app.data.entity;

import androidx.room.Index;
import androidx.annotation.Nullable;
import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import com.google.firebase.firestore.Exclude;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

@Entity(tableName = "medications", indices = {@Index("personId")})
public class Medication {

    @PrimaryKey
    @NonNull
    private String id;
    private String name;
    private String dosage;
    private String type;
    /** The first dose, "08:00 AM", shown on the card. Every dose's time is in {@link #doseTimes}. */
    private String time;
    /**
     * Each dose's time as minutes after midnight, in day order ("480,1200" = 08:00 and 20:00); see
     * DoseSchedule. Null in records saved before version 11 until the stored-data repair fills it in.
     */
    private String doseTimes;
    private int frequencyPerDay;
    private int timesTakenToday;
    private String startDate;
    private String endDate;

    private String selectedDays;
    /**
     * Every N days, every N weeks on {@link #selectedDays}, or monthly on a date ("every_days:2",
     * "every_weeks:2", "monthly:15"; see Recurrence). Null: the days of the week decide (version 12).
     */
    private String repeatRule;
    private String prescriptionUri;

    // Extra details
    private String doctorName;
    private String hospitalName;
    private int pillsLeft;

    @ColumnInfo(name = "status")
    private String dbStatus;
    private String lastActionDate;
    /** Whose record this is: empty for you, else a {@link com.vitalflow.app.data.people.Person} id. */
    @NonNull
    @ColumnInfo(defaultValue = "")
    private String personId = "";
    /** When this record last changed on a phone (ms since 1970); the newer change wins when syncing. */
    @ColumnInfo(defaultValue = "0")
    private long updatedAt;
    /** This phone changed the record and has not uploaded it yet. Never uploaded itself. */
    @ColumnInfo(defaultValue = "0")
    private boolean pendingSync;

    @Ignore
    public Medication() {
    }

    @Ignore
    public Medication(String name, String dosage, String type, String time,
                      String doctorName, String hospitalName, String startDate, String endDate,
                      int pillsLeft, int frequencyPerDay, String selectedDays, String prescriptionUri) {
        this.id = UUID.randomUUID().toString();
        this.name = name;
        this.dosage = dosage;
        this.type = type;
        this.time = time;
        this.doctorName = doctorName;
        this.hospitalName = hospitalName;
        this.startDate = startDate;
        this.endDate = endDate;
        this.pillsLeft = pillsLeft;
        this.frequencyPerDay = frequencyPerDay;
        this.selectedDays = selectedDays != null ? selectedDays : "Everyday";
        this.timesTakenToday = 0;
        this.dbStatus = "PENDING";
        this.lastActionDate = "";
        this.prescriptionUri = prescriptionUri;
    }

    // Helper Constructor for Room DB
    public Medication(@NonNull String id, String name, String dosage, String type, String time,
                      String doctorName, String hospitalName, String startDate, String endDate,
                      int pillsLeft, String dbStatus, String lastActionDate,
                      int frequencyPerDay, int timesTakenToday, String selectedDays, String prescriptionUri) {
        this.id = id;
        this.name = name;
        this.dosage = dosage;
        this.type = type;
        this.time = time;
        this.doctorName = doctorName;
        this.hospitalName = hospitalName;
        this.startDate = startDate;
        this.endDate = endDate;
        this.pillsLeft = pillsLeft;
        this.dbStatus = dbStatus;
        this.lastActionDate = lastActionDate;
        this.frequencyPerDay = frequencyPerDay;
        this.selectedDays = selectedDays != null ? selectedDays : "Everyday";
        this.timesTakenToday = timesTakenToday;
        this.prescriptionUri = prescriptionUri;
    }

    // --- LOGIC METHODS ---

    // 1. Reset Logic: Resets counter if it's a new day
    public void checkDailyReset() {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
        if (!today.equals(lastActionDate)) {
            timesTakenToday = 0;
            dbStatus = "PENDING";
            lastActionDate = today;
        }
    }

    // 2. Status Logic
    public String getStatus() {
        checkDailyReset(); // Ensure fresh state
        if (timesTakenToday >= frequencyPerDay && frequencyPerDay > 0) return "TAKEN"; // Fully Done
        if ("SKIPPED".equals(dbStatus)) return "SKIPPED";
        return "PENDING";
    }

    // --- GETTERS & SETTERS ---
    @NonNull
    public String getId() {
        return id;
    }

    public void setId(@NonNull String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDosage() {
        return dosage;
    }

    public void setDosage(String dosage) {
        this.dosage = dosage;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public String getDoseTimes() {
        return doseTimes;
    }

    public void setDoseTimes(String doseTimes) {
        this.doseTimes = doseTimes;
    }

    public String getRepeatRule() {
        return repeatRule;
    }

    public void setRepeatRule(String repeatRule) {
        this.repeatRule = repeatRule;
    }

    public String getDoctorName() {
        return doctorName;
    }

    public void setDoctorName(String doctorName) {
        this.doctorName = doctorName;
    }

    public String getHospitalName() {
        return hospitalName;
    }

    public void setHospitalName(String hospitalName) {
        this.hospitalName = hospitalName;
    }

    public int getPillsLeft() {
        return pillsLeft;
    }

    public void setPillsLeft(int pillsLeft) {
        this.pillsLeft = pillsLeft;
    }

    // DB Accessors
    public String getDbStatus() {
        return dbStatus;
    }

    public void setDbStatus(String dbStatus) {
        this.dbStatus = dbStatus;
    }

    public String getLastActionDate() {
        return lastActionDate;
    }

    public void setLastActionDate(String lastActionDate) {
        this.lastActionDate = lastActionDate;
    }

    // New Fields Accessors
    public String getStartDate() {
        return startDate;
    }

    public void setStartDate(String startDate) {
        this.startDate = startDate;
    }

    public String getEndDate() {
        return endDate;
    }

    public void setEndDate(String endDate) {
        this.endDate = endDate;
    }

    public int getFrequencyPerDay() {
        return frequencyPerDay;
    }

    public void setFrequencyPerDay(int frequencyPerDay) {
        this.frequencyPerDay = frequencyPerDay;
    }

    public int getTimesTakenToday() {
        return timesTakenToday;
    }

    public void setTimesTakenToday(int timesTakenToday) {
        this.timesTakenToday = timesTakenToday;
    }

    public String getSelectedDays() {
        return selectedDays;
    }

    public void setSelectedDays(String selectedDays) {
        this.selectedDays = selectedDays;
    }

    public String getPrescriptionUri() {
        return prescriptionUri;
    }

    public void setPrescriptionUri(String prescriptionUri) {
        this.prescriptionUri = prescriptionUri;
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
