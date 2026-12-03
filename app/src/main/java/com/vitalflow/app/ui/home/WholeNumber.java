package com.vitalflow.app.ui.home;

import androidx.annotation.Nullable;

/** A whole number typed by the person, within bounds; anything else (or too long) is null. */
final class WholeNumber {

    private WholeNumber() {
    }

    @Nullable
    static Integer parse(@Nullable CharSequence text, int min, int max) {
        if (text == null) return null;
        String s = text.toString().trim();
        if (s.isEmpty() || s.length() > 9) return null;
        try {
            int value = Integer.parseInt(s);
            return value >= min && value <= max ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
