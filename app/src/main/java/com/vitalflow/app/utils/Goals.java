package com.vitalflow.app.utils;

import android.content.Context;

/**
 * The person's goals. Water is the one setting every new day starts from (chosen on onboarding,
 * changed from Home's Goal button); each day's row keeps its own copy, so past days keep the goal
 * they had. Steps and sleep are set on Home's rows and their history pages.
 */
public final class Goals {

    public static final int DEFAULT_WATER_ML = 2000;
    private static final String PREFS = "vital_prefs";
    private static final String KEY_WATER = "daily_water_goal_ml";
    public static final int DEFAULT_STEPS = 10_000;
    public static final float DEFAULT_SLEEP_HOURS = 8f;
    private static final String KEY_STEPS = "step_goal";
    private static final String KEY_SLEEP = "sleep_goal_hours";

    private Goals() {
    }

    public static int water(Context context) {
        int ml = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_WATER, DEFAULT_WATER_ML);
        return ml > 0 ? ml : DEFAULT_WATER_ML;
    }

    public static void setWater(Context context, int ml) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_WATER, ml).apply();
    }

    public static int steps(Context context) {
        int steps = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_STEPS, DEFAULT_STEPS);
        return steps > 0 ? steps : DEFAULT_STEPS;
    }

    public static void setSteps(Context context, int steps) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_STEPS, steps).apply();
    }

    public static float sleepHours(Context context) {
        float hours = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat(KEY_SLEEP, DEFAULT_SLEEP_HOURS);
        return hours > 0 ? hours : DEFAULT_SLEEP_HOURS;
    }

    public static void setSleepHours(Context context, float hours) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat(KEY_SLEEP, hours).apply();
    }
}
