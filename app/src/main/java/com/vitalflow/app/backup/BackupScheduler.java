package com.vitalflow.app.backup;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.concurrent.TimeUnit;

/**
 * Schedules automatic backups from the choices in Settings (stored in vital_prefs). Android runs
 * background work around the chosen time, not exactly at it.
 */
public final class BackupScheduler {

    public static final String KEY_FREQUENCY = "sync_frequency";
    public static final String KEY_TIME = "backup_time";

    private static final String WORK_SCHEDULED = "vitalflow_scheduled_backup";
    private static final String WORK_BACK_ONLINE = "vitalflow_backup_back_online";
    private static final String WORK_NOW = "vitalflow_backup_now";
    /** The schedule used by older versions (no time of day, no offline handling). */
    private static final String WORK_OLD = "vitalflow_auto_sync";

    private BackupScheduler() {
    }

    public static BackupSchedule.Frequency frequency(Context context) {
        return BackupSchedule.Frequency.fromSaved(prefs(context).getString(KEY_FREQUENCY, null));
    }

    public static LocalTime time(Context context) {
        return BackupSchedule.parseTime(prefs(context).getString(KEY_TIME, null));
    }

    /** Saves the choices and (re)schedules; Off cancels automatic backups. */
    public static void set(Context context, BackupSchedule.Frequency frequency, LocalTime time) {
        prefs(context).edit()
                .putString(KEY_FREQUENCY, frequency.saved)
                .putString(KEY_TIME, time.toString())
                .apply();
        schedule(context, frequency, time, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE);
    }

    /** At app start: moves older schedules to this one and keeps an existing one as it is. */
    public static void ensureScheduled(Context context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_OLD);
        schedule(context, frequency(context), time(context), ExistingPeriodicWorkPolicy.KEEP);
    }

    /** "Back up now" from a notification: runs as soon as there is internet. */
    static void backUpNow(Context context) {
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(ScheduledBackupWorker.class)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build();
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.REPLACE, request);
    }

    /** After a missed backup: one message when the phone is back online. */
    static void askWhenBackOnline(Context context) {
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(BackOnlineWorker.class)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build();
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_BACK_ONLINE, ExistingWorkPolicy.KEEP, request);
    }

    private static void schedule(Context context, BackupSchedule.Frequency frequency, LocalTime time,
                                 ExistingPeriodicWorkPolicy policy) {
        WorkManager wm = WorkManager.getInstance(context);
        if (!frequency.isOn()) {
            wm.cancelUniqueWork(WORK_SCHEDULED);
            return;
        }
        long delayMinutes = BackupSchedule.untilNext(LocalDateTime.now(), time).toMinutes();
        // No network constraint: an offline run must be able to tell the person (see the worker).
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                ScheduledBackupWorker.class, frequency.days, TimeUnit.DAYS)
                .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                .build();
        wm.enqueueUniquePeriodicWork(WORK_SCHEDULED, policy, request);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
    }
}
