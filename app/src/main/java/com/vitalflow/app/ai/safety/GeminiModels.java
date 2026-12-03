package com.vitalflow.app.ai.safety;

import androidx.annotation.Nullable;

/**
 * The Gemini models a person can choose in Settings. Checked against the live API on
 * 3 December 2026; check again before each release, since preview models are retired
 * (docs/AI_SAFETY.md §2). A saved model that is no longer listed falls back to the default.
 */
public final class GeminiModels {

    /** Confirmed working; do not change without testing (CLAUDE.md). */
    public static final String DEFAULT = "gemini-3-flash-preview";

    public static final String[] CHOICES = {
            DEFAULT,                    // fast, good for chat
            "gemini-3.5-flash-lite",    // lightest and quickest
            "gemini-3.5-flash",         // newer, often busy
            "gemini-3.8-flash",         // newest flash
            "gemini-3.1-pro-preview",   // most capable; needs a paid key
    };

    private GeminiModels() {
    }

    public static boolean isListed(@Nullable String model) {
        if (model == null) return false;
        for (String m : CHOICES) if (m.equals(model)) return true;
        return false;
    }

    public static String usable(@Nullable String saved) {
        return isListed(saved) ? saved : DEFAULT;
    }
}
