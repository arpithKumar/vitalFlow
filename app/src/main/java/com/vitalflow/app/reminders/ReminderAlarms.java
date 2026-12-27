package com.vitalflow.app.reminders;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;
import androidx.work.WorkManager;

import com.vitalflow.app.data.fitness.FitnessSettings;
import com.vitalflow.app.utils.AppLog;

import java.time.LocalTime;
import java.time.ZonedDateTime;

/**
 * The alarms of the time-of-day reminders: water, each health reminder (cycle, doses left, readings,
 * sleep), the report check and the workout reminder. One alarm per reminder, for its next time
 * ({@link ReminderTimes}); when it rings, {@link ReminderAlarmReceiver} shows the reminder (if its rules
 * say so) and sets the next one.
 *
 * <p>As the medication alarms ({@link MedReminderScheduler}): exact, and delivered while the phone
 * sleeps, when the user allows "Alarms &amp; reminders" (Android 12+); otherwise Android chooses when,
 * which can be up to an hour late. WorkManager was used before and held reminders back until the app
 * was opened. Everything is set again on start, reboot, app update, clock, time zone and permission
 * changes ({@link ReminderRescheduleReceiver}).
 */
public final class ReminderAlarms {

    private static final String TAG = "ReminderAlarms";
    static final String ACTION_DUE = "com.vitalflow.app.action.REMINDER_DUE";
    static final String EXTRA_KIND = "kind";
    /** Phone setting (not backed up): when the water alarm is set to ring, epoch millis. */
    private static final String PREFS = "reminder_prefs";
    private static final String KEY_WATER_AT = "water_next_at";
    static final String KEY_WATER_INTERVAL = "water_reminder_interval";
    static final String KEY_NOTIFICATIONS = "notifications";
    private static final LocalTime REPORT_CHECK = LocalTime.of(18, 0);
    /** WorkManager names of the checks these alarms replace. */
    private static final String[] OLD_WORK = {"daily_health_reminder", "report_reminders", "workout_reminder",
            "health_cycle", "health_doses", "health_readings", "health_sleep"};

    public enum Kind {
        WATER(null), REPORT(null), WORKOUT(null),
        CYCLE(HealthReminders.Slot.CYCLE), DOSES(HealthReminders.Slot.DOSES),
        READINGS(HealthReminders.Slot.READINGS), SLEEP(HealthReminders.Slot.SLEEP);

        @Nullable
        final HealthReminders.Slot slot;

        Kind(@Nullable HealthReminders.Slot slot) {
            this.slot = slot;
        }

        public static Kind of(HealthReminders.Slot slot) {
            for (Kind k : values()) if (k.slot == slot) return k;
            throw new IllegalArgumentException(slot.name());
        }

        /** Identifies this reminder's alarm, the same on every run. */
        int requestCode() {
            return 4700 + ordinal();
        }
    }

    private ReminderAlarms() {
    }

    /** On start, reboot and the other system changes: every reminder that is on is set, the rest cancelled. */
    public static void ensureAll(Context c) {
        WorkManager work = WorkManager.getInstance(c);
        for (String name : OLD_WORK) work.cancelUniqueWork(name);
        for (Kind kind : Kind.values()) set(c, kind, false);
    }

    /** After a reminder's switch, time or interval changed: set again (water counts from now). */
    public static void changed(Context c, Kind kind) {
        set(c, kind, true);
    }

    /** Whether the reminder is switched on (its rules may still skip a day when it rings). */
    static boolean isOn(Context c, Kind kind) {
        if (kind.slot != null) return HealthReminders.isOn(c, kind.slot);
        SharedPreferences vital = c.getSharedPreferences(HealthReminders.PREFS, Context.MODE_PRIVATE);
        return switch (kind) {
            case WATER -> vital.getInt(KEY_WATER_INTERVAL, 0) > 0 && vital.getBoolean(KEY_NOTIFICATIONS, true);
            case REPORT -> vital.getBoolean(ReportReminderCheck.KEY_WEEKLY, true)
                    || vital.getBoolean(ReportReminderCheck.KEY_MONTHLY, true);
            case WORKOUT -> FitnessSettings.of(c).reminderOn();
            default -> false;
        };
    }

    /** {@code fromNow}: water counts a whole interval from now instead of keeping the time already set. */
    static void set(Context c, Kind kind, boolean fromNow) {
        AlarmManager alarms = c.getSystemService(AlarmManager.class);
        if (alarms == null) return;
        PendingIntent pending = pendingIntent(c, kind);
        SharedPreferences prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!isOn(c, kind)) {
            alarms.cancel(pending);
            if (kind == Kind.WATER) prefs.edit().remove(KEY_WATER_AT).apply();
            return;
        }
        ZonedDateTime at = next(c, kind, fromNow, prefs, ZonedDateTime.now());
        long when = at.toInstant().toEpochMilli();
        if (kind == Kind.WATER) prefs.edit().putLong(KEY_WATER_AT, when).apply();
        if (MedReminderScheduler.canRingOnTime(c)) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending);
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending);
        }
        AppLog.debug(TAG, kind + " reminder set for " + at);
    }

    private static ZonedDateTime next(Context c, Kind kind, boolean fromNow, SharedPreferences prefs,
                                      ZonedDateTime now) {
        if (kind.slot != null) return ReminderTimes.nextDaily(minutes(HealthReminders.time(c, kind.slot)), now);
        return switch (kind) {
            case WATER -> {
                int interval = c.getSharedPreferences(HealthReminders.PREFS, Context.MODE_PRIVATE)
                        .getInt(KEY_WATER_INTERVAL, 0);
                yield fromNow ? ReminderTimes.nextWater(interval, now)
                        : ReminderTimes.waterAfterRestart(prefs.getLong(KEY_WATER_AT, 0), interval, now);
            }
            case REPORT -> ReminderTimes.nextDaily(minutes(REPORT_CHECK), now);
            case WORKOUT -> ReminderTimes.nextDaily(FitnessSettings.of(c).reminderTime(), now);
            default -> throw new IllegalArgumentException(kind.name());
        };
    }

    private static int minutes(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }

    private static PendingIntent pendingIntent(Context c, Kind kind) {
        Intent intent = new Intent(c, ReminderAlarmReceiver.class)
                .setAction(ACTION_DUE)
                .putExtra(EXTRA_KIND, kind.name());
        return PendingIntent.getBroadcast(c, kind.requestCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
