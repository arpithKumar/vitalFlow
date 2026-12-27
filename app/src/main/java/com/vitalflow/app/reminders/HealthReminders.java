package com.vitalflow.app.reminders;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;

/**
 * The health reminders' settings (Settings › Notifications) and their daily checks: one alarm a day
 * per reminder, at its time ({@link ReminderAlarms}), checked by {@link HealthReminderCheck}. Turned
 * off, its alarm is cancelled.
 */
public final class HealthReminders {

    public enum Slot {
        CYCLE("nudge_cycle_on", true, "nudge_cycle_time", 9 * 60),
        DOSES("nudge_doses_on", true, "nudge_doses_time", 20 * 60),
        READINGS("nudge_readings_on", false, null, 18 * 60),
        /** "How did you sleep?" in the morning, only when last night isn't logged (on for everyone). */
        SLEEP("nudge_sleep_on", true, "nudge_sleep_time", 8 * 60);

        public final String onKey;
        final boolean onByDefault;
        /** Minutes after midnight; null when the time is fixed. */
        final String timeKey;
        final int defaultMinutes;

        Slot(String onKey, boolean onByDefault, String timeKey, int defaultMinutes) {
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
        ReminderAlarms.changed(c, ReminderAlarms.Kind.of(slot));
    }

    public static LocalTime time(Context c, Slot slot) {
        int minutes = slot.timeKey == null ? slot.defaultMinutes : prefs(c).getInt(slot.timeKey, slot.defaultMinutes);
        return LocalTime.of(minutes / 60, minutes % 60);
    }

    public static void setTime(Context c, Slot slot, LocalTime time) {
        if (slot.timeKey == null) return;
        prefs(c).edit().putInt(slot.timeKey, time.getHour() * 60 + time.getMinute()).apply();
        ReminderAlarms.changed(c, ReminderAlarms.Kind.of(slot));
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

}
