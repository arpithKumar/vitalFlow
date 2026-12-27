package com.vitalflow.app.data.dao;

import androidx.lifecycle.LiveData;
import androidx.annotation.Nullable;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.SyncDeletion;
import com.vitalflow.app.data.entity.Vital;

import java.util.List;

import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;

/**
 * All database access. For the five synced tables there are two kinds of write:
 * <ul>
 *   <li>{@code insertX} / {@code deleteX}: changes made by the user or the app. They stamp
 *       {@code updatedAt} with the current time and mark the record {@code pendingSync} (to upload);
 *       deletions are logged in {@code sync_deletions} so the next sync deletes the record on the
 *       user's other phones too.</li>
 *   <li>{@code putX} / {@code removeX}: used only by sync to apply what came from the cloud. They keep
 *       the cloud's {@code updatedAt}, leave {@code pendingSync} off, and log nothing.</li>
 *   <li>{@code markXUploaded}: clears {@code pendingSync} after an upload, unless the record changed
 *       again meanwhile.</li>
 * </ul>
 */
@Dao
public interface AppDao {

    // --- SYNC BOOKKEEPING ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    Completable insertDeletion(SyncDeletion deletion);

    @Query("DELETE FROM sync_deletions WHERE collection = :collection AND docId = :docId")
    Completable clearDeletion(String collection, String docId);

    @Query("SELECT * FROM sync_deletions")
    Single<List<SyncDeletion>> getAllDeletionsSync();

    /** A deletion to upload; saving the record again cancels it (for example "Undo"). */
    default Completable logDeletion(String collection, String docId) {
        return insertDeletion(new SyncDeletion(collection, docId, System.currentTimeMillis()));
    }

    // --- VITALS ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    Completable putVital(Vital vital);

    @Query("DELETE FROM vitals WHERE id = :id")
    Completable removeVital(String id);

    @Query("UPDATE vitals SET pendingSync = 0 WHERE id = :id AND updatedAt = :updatedAt")
    Completable markVitalUploaded(String id, long updatedAt);

    default Completable insertVital(Vital vital) {
        vital.setUpdatedAt(System.currentTimeMillis());
        vital.setPendingSync(true);
        return clearDeletion(SyncDeletion.VITALS, vital.getId()).andThen(putVital(vital));
    }

    /** Deletes a reading here and, through the deletion marker, from the backup and other phones. */
    default Completable deleteVital(Vital vital) {
        return logDeletion(SyncDeletion.VITALS, vital.getId()).andThen(removeVital(vital.getId()));
    }

    @Query("SELECT * FROM vitals ORDER BY timestamp DESC")
    LiveData<List<Vital>> getAllVitals();

    // Get latest vital by type (for Dashboard Cards)
    @Query("SELECT * FROM vitals WHERE type = :type ORDER BY timestamp DESC LIMIT 1")
    LiveData<Vital> getLatestVital(String type);

    // --- MEDICATIONS ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    Completable putMedication(Medication medication);

    @Query("DELETE FROM medications WHERE id = :id")
    Completable removeMedication(String id);

    @Query("UPDATE medications SET pendingSync = 0 WHERE id = :id AND updatedAt = :updatedAt")
    Completable markMedicationUploaded(String id, long updatedAt);

    default Completable insertMedication(Medication medication) {
        medication.setUpdatedAt(System.currentTimeMillis());
        medication.setPendingSync(true);
        return clearDeletion(SyncDeletion.MEDICATIONS, medication.getId()).andThen(putMedication(medication));
    }

    @Query("SELECT * FROM medications")
    LiveData<List<Medication>> getAllMedications();

    default Completable deleteMedication(Medication medication) {
        return logDeletion(SyncDeletion.MEDICATIONS, medication.getId()).andThen(removeMedication(medication.getId()));
    }

    // --- DAILY HEALTH (Water/Steps) ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    Completable putDailyHealth(DailyHealth health);

    @Query("DELETE FROM daily_health WHERE date = :date")
    Completable removeDailyHealth(String date);

    @Query("UPDATE daily_health SET pendingSync = 0 WHERE date = :date AND updatedAt = :updatedAt")
    Completable markDailyHealthUploaded(String date, long updatedAt);

    default Completable insertDailyHealth(DailyHealth health) {
        health.setUpdatedAt(System.currentTimeMillis());
        health.setPendingSync(true);
        return clearDeletion(SyncDeletion.DAILY_HEALTH, health.getDate()).andThen(putDailyHealth(health));
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    Completable putDailyHealthIfAbsent(DailyHealth health);

    @Query("UPDATE daily_health SET stepCount = :steps, updatedAt = :now, pendingSync = 1 "
            + "WHERE date = :date AND stepCount < :steps")
    Completable raiseDailySteps(String date, int steps, long now);

    @Query("UPDATE daily_health SET sleepDuration = :sleep, updatedAt = :now, pendingSync = 1 "
            + "WHERE date = :date AND sleepByUser = 0 AND (sleepDuration IS NULL OR sleepDuration != :sleep)")
    Completable setDailySleep(String date, String sleep, long now);

    @Query("UPDATE daily_health SET sleepDuration = :sleep, sleepStart = :start, sleepEnd = :end, sleepByUser = 1, "
            + "updatedAt = :now, pendingSync = 1 WHERE date = :date")
    Completable setOwnSleep(String date, String sleep, String start, String end, long now);

    /** Removes the person's own entry for a night; Health Connect may fill it again. */
    @Query("UPDATE daily_health SET sleepDuration = '0h 0m', sleepStart = NULL, sleepEnd = NULL, sleepByUser = 0, "
            + "updatedAt = :now, pendingSync = 1 WHERE date = :date")
    Completable clearSleepOfDay(String date, long now);

    @Query("SELECT * FROM daily_health WHERE date >= :from AND date <= :to ORDER BY date")
    LiveData<List<DailyHealth>> getDaysBetween(String from, String to);

    @Query("UPDATE daily_health SET waterIntakeMl = waterIntakeMl + :ml, updatedAt = :now, pendingSync = 1 WHERE date = :date")
    Completable addWaterToDay(String date, int ml, long now);

    @Query("UPDATE daily_health SET waterIntakeMl = 0, updatedAt = :now, pendingSync = 1 WHERE date = :date")
    Completable resetWaterOfDay(String date, long now);

    @Query("UPDATE daily_health SET moodRating = :mood, updatedAt = :now, pendingSync = 1 WHERE date = :date")
    Completable setMoodOfDay(String date, int mood, long now);

    /**
     * Makes sure the day has a row (with the person's water goal, {@code goalMl}, when new), so
     * single-column updates have one to change.
     */
    default Completable ensureDay(String date, int goalMl, long now) {
        DailyHealth empty = new DailyHealth(date, 0, goalMl, 0, "0h 0m", 0);
        empty.setUpdatedAt(now);
        empty.setPendingSync(true);
        return clearDeletion(SyncDeletion.DAILY_HEALTH, date).andThen(putDailyHealthIfAbsent(empty));
    }

    // One statement per change, so quick taps and saves from other screens all count.

    default Completable addWater(String date, int ml, int goalMl, long now) {
        return ensureDay(date, goalMl, now).andThen(addWaterToDay(date, ml, now));
    }

    default Completable resetWater(String date, int goalMl, long now) {
        return ensureDay(date, goalMl, now).andThen(resetWaterOfDay(date, now));
    }

    /**
     * A night the person logged ({@code date} is the morning they woke up); Health Connect leaves it
     * alone from then on.
     */
    default Completable logSleep(String date, String sleep, String start, String end, int goalMl, long now) {
        return ensureDay(date, goalMl, now).andThen(setOwnSleep(date, sleep, start, end, now));
    }

    default Completable setMood(String date, int mood, int goalMl, long now) {
        return ensureDay(date, goalMl, now).andThen(setMoodOfDay(date, mood, now));
    }

    /**
     * Health Connect's steps (kept only when higher) and sleep for a day. Each column is updated in
     * one statement, so what the user saved meanwhile (water, mood, goal) is never overwritten.
     * Creates the day's row if there is none. {@code sleep} "0h 0m" or null means none recorded.
     */
    default Completable applyHealthConnect(String date, @Nullable Long steps, @Nullable String sleep, int goalMl,
                                           long now) {
        Completable result = ensureDay(date, goalMl, now);
        if (steps != null && steps > 0) {
            result = result.andThen(raiseDailySteps(date, (int) Math.min(steps, Integer.MAX_VALUE), now));
        }
        if (sleep != null && !sleep.equals("0h 0m")) result = result.andThen(setDailySleep(date, sleep, now));
        return result;
    }

    default Completable deleteDailyHealth(String date) {
        return logDeletion(SyncDeletion.DAILY_HEALTH, date).andThen(removeDailyHealth(date));
    }

    @Query("SELECT * FROM daily_health WHERE date = :date")
    LiveData<DailyHealth> getDailyHealth(String date);

    // --- RAW QUERIES FOR SYNC (Non-LiveData) ---
    @Query("SELECT * FROM medications")
    Single<List<Medication>> getAllMedicationsSync();

    @Query("SELECT * FROM vitals")
    Single<List<Vital>> getAllVitalsSync();

    @Query("SELECT * FROM daily_health")
    Single<List<DailyHealth>> getAllDailyHealthSync();

    @Query("SELECT * FROM daily_health WHERE date = :date LIMIT 1")
    Maybe<DailyHealth> getDailyHealthSync(String date);

    @Query("SELECT * FROM daily_health ORDER BY date DESC LIMIT 7")
    Single<List<DailyHealth>> getLastSevenDaysSync();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    Completable putPeriodLog(PeriodLog log);

    @Query("DELETE FROM period_logs WHERE date = :date")
    Completable removePeriodLog(String date);

    @Query("UPDATE period_logs SET pendingSync = 0 WHERE date = :date AND updatedAt = :updatedAt")
    Completable markPeriodLogUploaded(String date, long updatedAt);

    default Completable insertPeriodLog(PeriodLog log) {
        log.updatedAt = System.currentTimeMillis();
        log.pendingSync = true;
        return clearDeletion(SyncDeletion.PERIOD_LOGS, log.date).andThen(putPeriodLog(log));
    }

    default Completable deletePeriodLog(String date) {
        return logDeletion(SyncDeletion.PERIOD_LOGS, date).andThen(removePeriodLog(date));
    }

    @Query("SELECT * FROM period_logs WHERE isFlow = 1 ORDER BY date DESC LIMIT 1")
    Maybe<PeriodLog> getLastPeriodLogSync();

    @Query("SELECT * FROM period_logs ORDER BY date DESC")
    Single<List<PeriodLog>> getAllLogsSync();

    /** All period logs, newest first; updates on every change (also from sync or a restore). */
    @Query("SELECT * FROM period_logs ORDER BY date DESC")
    LiveData<List<PeriodLog>> observeAllLogs();

    @Query("SELECT * FROM daily_health ORDER BY date DESC LIMIT 30")
    Single<List<DailyHealth>> getLast30DaysSync();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    Completable putFoodLog(FoodLog log);

    @Query("DELETE FROM food_logs WHERE id = :id")
    Completable removeFoodLog(String id);

    @Query("UPDATE food_logs SET pendingSync = 0 WHERE id = :id AND updatedAt = :updatedAt")
    Completable markFoodLogUploaded(String id, long updatedAt);

    default Completable insertFoodLog(FoodLog log) {
        log.updatedAt = System.currentTimeMillis();
        log.pendingSync = true;
        return clearDeletion(SyncDeletion.FOOD_LOGS, log.id).andThen(putFoodLog(log));
    }

    /** Same as {@link #insertFoodLog}: saving replaces the record with the same id. */
    default Completable updateFoodLog(FoodLog log) {
        return insertFoodLog(log);
    }

    default Completable deleteFoodLog(FoodLog log) {
        return logDeletion(SyncDeletion.FOOD_LOGS, log.id).andThen(removeFoodLog(log.id));
    }

    @Query("SELECT * FROM food_logs WHERE date = :date ORDER BY time DESC")
    LiveData<List<FoodLog>> getFoodLogsForDate(String date);

    @Query("SELECT SUM(calories) FROM food_logs WHERE date = :date")
    LiveData<Integer> getTotalCaloriesForDate(String date);

    @Query("SELECT * FROM food_logs WHERE date = :date")
    Single<List<FoodLog>> getFoodLogsSync(String date);

    @Query("SELECT * FROM daily_health WHERE date = :date")
    Single<List<DailyHealth>> getDailyHealthListSync(String date);

    // --- FOR SYNC ---
    @Query("SELECT * FROM food_logs")
    Single<List<FoodLog>> getAllFoodLogsSync();

    /** Meals from {@code startDate} on; updates whenever a meal is added, changed or deleted. */
    @Query("SELECT * FROM food_logs WHERE date >= :startDate ORDER BY date ASC")
    LiveData<List<FoodLog>> observeFoodLogsFromDate(String startDate);

    @Query("SELECT * FROM medications WHERE id = :id LIMIT 1")
    Single<Medication> getMedicationById(String id);

    @Query("SELECT * FROM daily_health WHERE date LIKE :monthPrefix || '%'")
    Single<List<DailyHealth>> getDailyHealthForMonthSync(String monthPrefix);

    @Query("SELECT * FROM period_logs WHERE date LIKE :monthPrefix || '%'")
    Single<List<PeriodLog>> getPeriodLogsForMonthSync(String monthPrefix);

    // --- MEDICATION HISTORY ---
    /** Saves an entry as it is (a restored one keeps its sync state); replaces one with the same syncId. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    Completable putMedicationHistory(MedicationHistory entry);

    /** Logs a dose event made on this phone; it goes up with the next backup. */
    default Completable insertMedicationHistory(MedicationHistory entry) {
        if (entry.syncId.isEmpty()) entry.syncId = java.util.UUID.randomUUID().toString();
        entry.updatedAt = System.currentTimeMillis();
        entry.pendingSync = true;
        return clearDeletion(SyncDeletion.MEDICATION_HISTORY, entry.syncId).andThen(putMedicationHistory(entry));
    }

    @Query("DELETE FROM medication_history WHERE syncId = :syncId")
    Completable removeMedicationHistory(String syncId);

    @Query("UPDATE medication_history SET pendingSync = 0 WHERE syncId = :syncId AND updatedAt = :updatedAt")
    Completable markMedicationHistoryUploaded(String syncId, long updatedAt);

    @Query("SELECT * FROM medication_history WHERE medId = :medId AND action = :action "
            + "ORDER BY timestamp DESC, id DESC LIMIT 1")
    Maybe<MedicationHistory> getLatestHistory(String medId, String action);

    /** Removes the newest {@code action} entry of a medication (used by Undo), from the backup too. */
    default Completable removeLatestHistory(String medId, String action) {
        return getLatestHistory(medId, action).flatMapCompletable(entry ->
                logDeletion(SyncDeletion.MEDICATION_HISTORY, entry.syncId)
                        .andThen(removeMedicationHistory(entry.syncId)));
    }

    @Query("SELECT * FROM medication_history WHERE medId = :medId ORDER BY timestamp DESC LIMIT 50")
    Single<List<MedicationHistory>> getHistoryForMed(String medId);

    @Query("SELECT * FROM medication_history WHERE timestamp >= :since ORDER BY timestamp DESC")
    Single<List<MedicationHistory>> getMedicationHistorySince(long since);

    @Query("SELECT * FROM medication_history ORDER BY timestamp DESC LIMIT 100")
    Single<List<MedicationHistory>> getAllMedicationHistory();

    /** Every dose ever logged, oldest first (backups need all of it, not the latest 100). */
    @Query("SELECT * FROM medication_history ORDER BY timestamp, id")
    Single<List<MedicationHistory>> getEveryMedicationHistorySync();
}