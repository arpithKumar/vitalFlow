package com.vitalflow.app.data.account;

import android.content.Context;

import com.vitalflow.app.backup.BackupScheduler;
import com.vitalflow.app.reminders.ReminderAlarms;
import com.vitalflow.app.ui.safety.MedicalIdNotification;
import com.vitalflow.app.ui.theme.ThemeMode;

/** After settings came back from the backup: everything that runs on them follows the new values. */
public final class RestoredSettings {

    private RestoredSettings() {
    }

    /** Call on the main thread (the theme is applied right away). */
    public static void takeEffect(Context context) {
        BackupScheduler.set(context, BackupScheduler.frequency(context), BackupScheduler.time(context));
        // Water, health, report and workout reminders follow the restored switches, times and interval.
        for (ReminderAlarms.Kind kind : ReminderAlarms.Kind.values()) ReminderAlarms.changed(context, kind);
        MedicalIdNotification.refresh(context);
        ThemeMode.applySaved(context);
    }
}
