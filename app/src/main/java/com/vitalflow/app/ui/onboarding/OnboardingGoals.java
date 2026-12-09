package com.vitalflow.app.ui.onboarding;

import androidx.annotation.Nullable;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** The goals slide's choices and checks; what it saves goes where Home and Settings read it. */
final class OnboardingGoals {

    static final int[] WATER_CHOICES_ML = {1500, 2000, 2500, 3000};
    static final int[] SLEEP_CHOICES_H = {6, 7, 8, 9};
    static final int DEFAULT_WATER_ML = 2000;
    static final int DEFAULT_SLEEP_H = 8;
    static final int MIN_WATER_ML = 500, MAX_WATER_ML = 6000;

    /** Where the goals are saved (read by Home, Settings and the report). */
    static final String PREFS = "vital_prefs";
    static final String KEY_NAME = "onboard_name";
    static final String KEY_WATER = "daily_water_goal_ml";
    static final String KEY_SLEEP = "sleep_goal_hours";

    private OnboardingGoals() {
    }

    /** A typed water goal in ml, or null when it isn't a whole number from 500 to 6000. */
    @Nullable
    static Integer parseWater(@Nullable String text) {
        if (text == null) return null;
        try {
            int ml = Integer.parseInt(text.trim());
            return ml >= MIN_WATER_ML && ml <= MAX_WATER_ML ? ml : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 1500 → "1.5", 2000 → "2" (in the phone's number style). */
    static String litres(int ml, Locale locale) {
        DecimalFormat format = new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(locale));
        return format.format(ml / 1000.0);
    }

    @Nullable
    static String cleanName(@Nullable CharSequence name) {
        if (name == null) return null;
        String trimmed = name.toString().trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
