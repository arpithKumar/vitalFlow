package com.vitalflow.app.reminders;

import com.vitalflow.app.utils.AppLog;

import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.Set;

import javax.inject.Inject;

import com.vitalflow.app.ui.safety.MedicalIdNotification;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Alarms are lost on reboot, and reminder times are local time: when the clock, the time zone or the
 * exact-alarm permission changes, every reminder (medicines, water, health, report, workout) is set
 * again. These are system-only broadcasts.
 */
@AndroidEntryPoint
public class ReminderRescheduleReceiver extends BroadcastReceiver {

    // The Android 12 constant is a string copied in at build time; older phones never send that broadcast.
    @SuppressLint("InlinedApi")
    private static final Set<String> ACTIONS = Set.of(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED);

    @Inject
    MedReminderScheduler scheduler;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ACTIONS.contains(intent.getAction())) return;
        PendingResult result = goAsync();
        Schedulers.io().scheduleDirect(() -> {
            try {
                scheduler.rescheduleAll();
                ReminderAlarms.ensureAll(context);
                // After a reboot the lock-screen Medical ID is gone too.
                MedicalIdNotification.refreshNow(context);
            } catch (Exception e) {
                AppLog.error("MedReminders", "Could not set reminders", e);
            } finally {
                result.finish();
            }
        });
    }
}
