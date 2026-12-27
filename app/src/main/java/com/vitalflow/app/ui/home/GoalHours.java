package com.vitalflow.app.ui.home;

import androidx.annotation.Nullable;

import java.math.BigDecimal;

/** A sleep goal typed in hours ("8", "7.5" or "7,5"), kept to the nearest quarter hour. */
public final class GoalHours {

    static final float MIN = 3f;
    static final float MAX = 14f;

    private GoalHours() {
    }

    @Nullable
    public static Float parse(@Nullable CharSequence text) {
        if (text == null) return null;
        String s = text.toString().trim().replace(',', '.');
        if (s.isEmpty() || s.length() > 6) return null;
        float value;
        try {
            value = Float.parseFloat(s);
        } catch (NumberFormatException e) {
            return null;
        }
        if (Float.isNaN(value) || value < MIN || value > MAX) return null;
        return Math.round(value * 4) / 4f;
    }

    /** "8", "7.5", "7.25": the goal as the person would type it. */
    public static String format(float hours) {
        return new BigDecimal(Float.toString(hours)).stripTrailingZeros().toPlainString();
    }
}
