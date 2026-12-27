package com.vitalflow.app.data.fitness;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

/** Settings › Fitness (vital_prefs; backed up with the other settings). Yours; family members share them. */
@Singleton
public class FitnessSettings {

    static final String PREFS = "vital_prefs";
    public static final String KEY_WEEK_GOAL = "fitness_week_goal";
    public static final String KEY_UNITS = "fitness_units";
    public static final String KEY_REST = "fitness_rest_seconds";
    public static final String KEY_HC = "fitness_hc_workouts";
    public static final String KEY_FOCUS_VIEW = "fitness_focus_view";
    public static final String KEY_REMINDER_ON = "fitness_reminder_on";
    public static final String KEY_REMINDER_DAYS = "fitness_reminder_days";
    public static final String KEY_REMINDER_TIME = "fitness_reminder_time";

    public static final int DEFAULT_WEEK_GOAL = 3;
    public static final int DEFAULT_REST = 90;
    /** Monday, Wednesday, Friday (ISO day numbers). */
    public static final String DEFAULT_DAYS = "1,3,5";
    /** 18:00, minutes after midnight. */
    public static final int DEFAULT_TIME = 18 * 60;

    private final SharedPreferences prefs;

    @Inject
    public FitnessSettings(@ApplicationContext Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static FitnessSettings of(Context context) {
        return new FitnessSettings(context);
    }

    public int weekGoal() {
        return prefs.getInt(KEY_WEEK_GOAL, DEFAULT_WEEK_GOAL);
    }

    public void setWeekGoal(int goal) {
        prefs.edit().putInt(KEY_WEEK_GOAL, Math.max(1, Math.min(7, goal))).apply();
    }

    public String units() {
        return prefs.getString(KEY_UNITS, Units.forRegion(Locale.getDefault()));
    }

    public void setUnits(String units) {
        prefs.edit().putString(KEY_UNITS, Units.LB.equals(units) ? Units.LB : Units.KG).apply();
    }

    public int restSeconds() {
        return prefs.getInt(KEY_REST, DEFAULT_REST);
    }

    public void setRestSeconds(int seconds) {
        prefs.edit().putInt(KEY_REST, Math.max(15, Math.min(600, seconds))).apply();
    }

    public boolean healthConnectWorkouts() {
        return prefs.getBoolean(KEY_HC, true);
    }

    public void setHealthConnectWorkouts(boolean on) {
        prefs.edit().putBoolean(KEY_HC, on).apply();
    }

    public boolean reminderOn() {
        return prefs.getBoolean(KEY_REMINDER_ON, false);
    }

    public void setReminderOn(boolean on) {
        prefs.edit().putBoolean(KEY_REMINDER_ON, on).apply();
    }

    public String reminderDays() {
        return prefs.getString(KEY_REMINDER_DAYS, DEFAULT_DAYS);
    }

    public void setReminderDays(String days) {
        prefs.edit().putString(KEY_REMINDER_DAYS, days).apply();
    }

    public int reminderTime() {
        return prefs.getInt(KEY_REMINDER_TIME, DEFAULT_TIME);
    }

    public void setReminderTime(int minutes) {
        prefs.edit().putInt(KEY_REMINDER_TIME, minutes).apply();
    }

    /** The workout screen shows one exercise at a time (true, the default) or every exercise. */
    public boolean focusView() {
        return prefs.getBoolean(KEY_FOCUS_VIEW, true);
    }

    public void setFocusView(boolean on) {
        prefs.edit().putBoolean(KEY_FOCUS_VIEW, on).apply();
    }
}
