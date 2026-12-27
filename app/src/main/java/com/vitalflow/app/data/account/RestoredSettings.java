package com.vitalflow.app.data.account;

import android.content.Context;
import android.content.SharedPreferences;

import com.vitalflow.app.backup.BackupScheduler;
import com.vitalflow.app.reminders.HealthReminders;
import com.vitalflow.app.reminders.ReportReminderWorker;
import com.vitalflow.app.reminders.WorkoutReminders;
import com.vitalflow.app.ui.safety.MedicalIdNotification;
import com.vitalflow.app.ui.theme.ThemeMode;
import com.vitalflow.app.utils.NotificationHelper;

/** After settings came back from the backup: everything that runs on them follows the new values. */
public final class RestoredSettings {

    private RestoredSettings() {
    }

    /** Call on the main thread (the theme is applied right away). */
    public static void takeEffect(Context context) {
        BackupScheduler.set(context, BackupScheduler.frequency(context), BackupScheduler.time(context));
        HealthReminders.ensureScheduled(context);
        WorkoutReminders.schedule(context, true);
        ReportReminderWorker.ensureScheduled(context);
        SharedPreferences prefs = context.getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        int waterInterval = prefs.getInt("water_reminder_interval", 0);
        if (waterInterval > 0 && prefs.getBoolean("notifications", true)) {
            NotificationHelper.scheduleDailyReminder(context, waterInterval);
        }
        MedicalIdNotification.refresh(context);
        ThemeMode.applySaved(context);
    }
}
