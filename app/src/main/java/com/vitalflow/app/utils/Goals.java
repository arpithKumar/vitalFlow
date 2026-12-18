package com.vitalflow.app.utils;

import android.content.Context;

/**
 * The person's water goal, the one setting every new day starts from (chosen on onboarding, changed
 * from Home's Goal button). Each day's row keeps its own copy, so past days keep the goal they had.
 */
public final class Goals {

    public static final int DEFAULT_WATER_ML = 2000;
    private static final String PREFS = "vital_prefs";
    private static final String KEY_WATER = "daily_water_goal_ml";

    private Goals() {
    }

    public static int water(Context context) {
        int ml = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_WATER, DEFAULT_WATER_ML);
        return ml > 0 ? ml : DEFAULT_WATER_ML;
    }

    public static void setWater(Context context, int ml) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_WATER, ml).apply();
    }
}
