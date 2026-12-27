package com.vitalflow.app.ui.fitness;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

/**
 * The coach line is asked for only when tapped and kept for the day, until a workout is added or
 * changed (the signature), so reopening the tab never asks the AI again.
 */
final class CoachCache {

    private static final String PREFS = "fitness_coach";

    private CoachCache() {
    }

    @Nullable
    static String get(Context context, String signature) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return signature.equals(p.getString("signature", null)) ? p.getString("text", null) : null;
    }

    static void put(Context context, String signature, String text) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("signature", signature).putString("text", text).apply();
    }
}
