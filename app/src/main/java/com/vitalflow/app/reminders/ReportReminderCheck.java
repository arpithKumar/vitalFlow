package com.vitalflow.app.reminders;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.core.app.NotificationCompat;

import com.vitalflow.app.R;
import com.vitalflow.app.utils.NotificationChannels;
import com.vitalflow.app.utils.NotificationHelper;

import java.time.LocalDate;

/**
 * Once a day (its alarm rings at 18:00, {@link ReminderAlarms}) checks whether a weekly or monthly
 * report reminder is due ({@link ReportReminders}) and sends it. Each can be switched off in Settings.
 */
public final class ReportReminderCheck {

    public static final String KEY_WEEKLY = "report_reminder_weekly";
    public static final String KEY_MONTHLY = "report_reminder_monthly";
    private static final String KEY_LAST_WEEK = "report_reminder_last_week";
    private static final String KEY_LAST_MONTH = "report_reminder_last_month";

    private ReportReminderCheck() {
    }

    static void run(Context c) {
        SharedPreferences prefs = c.getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        for (ReportReminders.Due due : ReportReminders.due(LocalDate.now(),
                prefs.getString(KEY_LAST_WEEK, ""), prefs.getString(KEY_LAST_MONTH, ""),
                prefs.getBoolean(KEY_WEEKLY, true), prefs.getBoolean(KEY_MONTHLY, true))) {
            boolean weekly = due.kind() == ReportReminders.Kind.WEEKLY;
            notify(c, weekly);
            prefs.edit().putString(weekly ? KEY_LAST_WEEK : KEY_LAST_MONTH, due.key()).apply();
        }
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
