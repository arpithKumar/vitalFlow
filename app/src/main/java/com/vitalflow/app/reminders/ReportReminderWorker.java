package com.vitalflow.app.reminders;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.vitalflow.app.R;
import com.vitalflow.app.utils.NotificationChannels;
import com.vitalflow.app.utils.NotificationHelper;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.concurrent.TimeUnit;

/**
 * Once a day (in the evening) checks whether a weekly or monthly report reminder is due
 * ({@link ReportReminders}) and sends it. Each can be switched off in Settings.
 */
public class ReportReminderWorker extends Worker {

    public static final String KEY_WEEKLY = "report_reminder_weekly";
    public static final String KEY_MONTHLY = "report_reminder_monthly";
    private static final String KEY_LAST_WEEK = "report_reminder_last_week";
    private static final String KEY_LAST_MONTH = "report_reminder_last_month";
    private static final String WORK = "report_reminders";
    private static final LocalTime EVENING = LocalTime.of(18, 0);

    public ReportReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    /** Sets the daily check once (kept across restarts); the first one runs this evening. */
    public static void ensureScheduled(Context context) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime next = now.toLocalDate().atTime(EVENING);
        if (!next.isAfter(now)) next = next.plusDays(1);
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(ReportReminderWorker.class, 1, TimeUnit.DAYS)
                .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
                .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        SharedPreferences prefs = c.getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        for (ReportReminders.Due due : ReportReminders.due(LocalDate.now(),
                prefs.getString(KEY_LAST_WEEK, ""), prefs.getString(KEY_LAST_MONTH, ""),
                prefs.getBoolean(KEY_WEEKLY, true), prefs.getBoolean(KEY_MONTHLY, true))) {
            boolean weekly = due.kind() == ReportReminders.Kind.WEEKLY;
            notify(c, weekly);
            prefs.edit().putString(weekly ? KEY_LAST_WEEK : KEY_LAST_MONTH, due.key()).apply();
        }
        return Result.success();
    }

    private static void notify(Context c, boolean weekly) {
        int id = weekly ? 4401 : 4402;
        String body = c.getString(weekly ? R.string.notif_report_week_body : R.string.notif_report_month_body);
        android.app.PendingIntent open = NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_REPORT, id);
        NotificationHelper.post(c, id, NotificationHelper.lumen(c, NotificationChannels.REPORTS.id, R.color.lumen_hue_green)
                .setContentTitle(c.getString(weekly ? R.string.notif_report_week_title : R.string.notif_report_month_title))
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(open)
                .addAction(R.drawable.ic_tb_file_text, c.getString(R.string.notif_report_open_report), open));
    }
}
