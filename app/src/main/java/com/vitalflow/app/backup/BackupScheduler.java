package com.vitalflow.app.backup;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.work.Constraints;
import androidx.work.BackoffPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import com.vitalflow.app.data.repository.SyncRepository;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.concurrent.TimeUnit;

/**
 * Schedules automatic backups from the choices in Settings (stored in vital_prefs). At the chosen
 * time {@link ScheduledBackupWorker} wakes, sets the next time and queues {@link BackupUploadWorker},
 * which waits for internet. Android may start background work a little after the time, never before.
 */
public final class BackupScheduler {

    public static final String KEY_FREQUENCY = "sync_frequency";
    public static final String KEY_TIME = "backup_time";

    /** The wake-up at the chosen time (one at a time; each sets the next). */
    private static final String WORK_AT_TIME = "vitalflow_backup_at_time";
    /** The backup itself: one at a time, waits for internet, retried with backoff. */
    private static final String WORK_UPLOAD = "vitalflow_backup_now";
    /** Schedules used by older versions: a repeating job without internet access, and the back-online ask. */
    private static final String[] WORK_OLD = {"vitalflow_auto_sync", "vitalflow_scheduled_backup", "vitalflow_backup_back_online"};

    private static final long RETRY_AFTER_MINUTES = 10;
    private static final Duration MIN_GAP_AFTER_RUN = Duration.ofHours(1);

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
        schedule(context, ExistingWorkPolicy.REPLACE, Duration.ZERO);
    }

    /** At app start: moves older schedules to this one and keeps an existing one as it is. */
    public static void ensureScheduled(Context context) {
        WorkManager wm = WorkManager.getInstance(context);
        for (String old : WORK_OLD) wm.cancelUniqueWork(old);
        schedule(context, ExistingWorkPolicy.KEEP, Duration.ZERO);
    }

    /**
     * Called by the wake-up itself: the next one, from the saved choices, at least an hour away so a
     * changed clock or time zone can never make it run again straight away.
     */
    static void scheduleNext(Context context) {
        schedule(context, ExistingWorkPolicy.APPEND_OR_REPLACE, MIN_GAP_AFTER_RUN);
    }

    /** A backup now, or as soon as there is internet ("Try again", and each scheduled time). */
    static void backUpNow(Context context) {
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(BackupUploadWorker.class)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, RETRY_AFTER_MINUTES, TimeUnit.MINUTES)
                .build();
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_UPLOAD, ExistingWorkPolicy.REPLACE, request);
    }

    private static void schedule(Context context, ExistingWorkPolicy policy, Duration minGap) {
        WorkManager wm = WorkManager.getInstance(context);
        BackupSchedule.Frequency frequency = frequency(context);
        if (!frequency.isOn()) {
            wm.cancelUniqueWork(WORK_AT_TIME);
            return;
        }
        long last = prefs(context).getLong(SyncRepository.KEY_LAST_BACKUP, 0);
        LocalDateTime lastBackup = last > 0
                ? LocalDateTime.ofInstant(Instant.ofEpochMilli(last), ZoneId.systemDefault()) : null;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime next = BackupSchedule.nextRun(now.plus(minGap), time(context), frequency, lastBackup);
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(ScheduledBackupWorker.class)
                .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
                .build();
        wm.enqueueUniqueWork(WORK_AT_TIME, policy, request);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
    }
}
