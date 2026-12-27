package com.vitalflow.app.reminders;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.vitalflow.app.utils.AppLog;

import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * A time-of-day reminder's alarm ({@link ReminderAlarms}): sets its next alarm, then shows the
 * reminder if its rules say so. Only this app's own PendingIntents reach it.
 */
public class ReminderAlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ReminderAlarms.ACTION_DUE.equals(intent.getAction())) return;
        ReminderAlarms.Kind kind;
        try {
            kind = ReminderAlarms.Kind.valueOf(intent.getStringExtra(ReminderAlarms.EXTRA_KIND));
        } catch (IllegalArgumentException | NullPointerException e) {
            return;
        }
        Context app = context.getApplicationContext();
        PendingResult result = goAsync();
        Schedulers.io().scheduleDirect(() -> {
            try {
                // The next one first, so a failing check never stops the reminder for good.
                ReminderAlarms.set(app, kind, true);
                if (!ReminderAlarms.isOn(app, kind)) return;
                if (kind.slot != null) {
                    HealthReminderCheck.run(app, kind.slot);
                } else {
                    switch (kind) {
                        case WATER -> WaterReminder.show(app);
                        case REPORT -> ReportReminderCheck.run(app);
                        case WORKOUT -> WorkoutReminders.check(app);
                        default -> { }
                    }
                }
            } catch (Exception e) {
                AppLog.error("ReminderAlarms", "Reminder not shown", e);
            } finally {
                result.finish();
            }
        });
    }
}
