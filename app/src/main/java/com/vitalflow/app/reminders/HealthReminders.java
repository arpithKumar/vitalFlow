package com.vitalflow.app.reminders;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.work.Data;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * The health reminders' settings (Settings › Notifications) and their daily checks: one check a day
 * per reminder, at its time, run by {@link HealthReminderWorker}. Turned off, its check is cancelled.
 */
public final class HealthReminders {

    public enum Slot {
        CYCLE("health_cycle", "nudge_cycle_on", true, "nudge_cycle_time", 9 * 60),
        DOSES("health_doses", "nudge_doses_on", true, "nudge_doses_time", 20 * 60),
        READINGS("health_readings", "nudge_readings_on", false, null, 18 * 60),
        /** "How did you sleep?" in the morning, only when last night isn't logged (on for everyone). */
        SLEEP("health_sleep", "nudge_sleep_on", true, "nudge_sleep_time", 8 * 60);

        final String work;
        public final String onKey;
        final boolean onByDefault;
        /** Minutes after midnight; null when the time is fixed. */
        final String timeKey;
        final int defaultMinutes;

        Slot(String work, String onKey, boolean onByDefault, String timeKey, int defaultMinutes) {
            this.work = work;
            this.onKey = onKey;
            this.onByDefault = onByDefault;
            this.timeKey = timeKey;
            this.defaultMinutes = defaultMinutes;
        }
    }

    static final String PREFS = "vital_prefs";
    public static final String KEY_FERTILE = "nudge_fertile_on";
    public static final String KEY_READING_TYPES = "nudge_readings_types";
    static final String KEY_CYCLE_LAST = "nudge_cycle_last";
    static final String KEY_DOSES_LAST = "nudge_doses_last";
    static final String KEY_READINGS_LAST = "nudge_readings_last";
    static final String KEY_SLEEP_LAST = "nudge_sleep_last";
    static final String SLOT = "slot";
    /** Blood pressure, until the person picks others. */
    static final Set<String> DEFAULT_READING_TYPES = Set.of("Blood Pressure");

    private HealthReminders() {
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isOn(Context c, Slot slot) {
        return prefs(c).getBoolean(slot.onKey, slot.onByDefault);
    }

    public static void setOn(Context c, Slot slot, boolean on) {
        prefs(c).edit().putBoolean(slot.onKey, on).apply();
        schedule(c, slot, true);
    }

    public static LocalTime time(Context c, Slot slot) {
        int minutes = slot.timeKey == null ? slot.defaultMinutes : prefs(c).getInt(slot.timeKey, slot.defaultMinutes);
        return LocalTime.of(minutes / 60, minutes % 60);
    }

    public static void setTime(Context c, Slot slot, LocalTime time) {
        if (slot.timeKey == null) return;
        prefs(c).edit().putInt(slot.timeKey, time.getHour() * 60 + time.getMinute()).apply();
        schedule(c, slot, true);
    }

    public static boolean fertileOn(Context c) {
        return prefs(c).getBoolean(KEY_FERTILE, false);
    }

    public static void setFertileOn(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_FERTILE, on).apply();
    }

    public static Set<String> readingTypes(Context c) {
        return new HashSet<>(prefs(c).getStringSet(KEY_READING_TYPES, DEFAULT_READING_TYPES));
    }

    public static void setReadingTypes(Context c, Set<String> types) {
        prefs(c).edit().putStringSet(KEY_READING_TYPES, new HashSet<>(types)).apply();
    }

    /** On app start: every check that is on is set (kept across restarts), the others cancelled. */
    public static void ensureScheduled(Context c) {
        for (Slot slot : Slot.values()) schedule(c, slot, false);
    }

    /** {@code changed}: the time or switch was just changed, so the check is set again from now. */
    private static void schedule(Context c, Slot slot, boolean changed) {
        WorkManager wm = WorkManager.getInstance(c);
        if (!isOn(c, slot)) {
            wm.cancelUniqueWork(slot.work);
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime next = now.toLocalDate().atTime(time(c, slot));
        if (!next.isAfter(now)) next = next.plusDays(1);
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(HealthReminderWorker.class, 1, TimeUnit.DAYS)
                .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
                .setInputData(new Data.Builder().putString(SLOT, slot.name()).build())
                .build();
        wm.enqueueUniquePeriodicWork(slot.work,
                changed ? ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE : ExistingPeriodicWorkPolicy.KEEP, request);
    }
}
