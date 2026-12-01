package com.vitalflow.app.privacy;

import android.content.Context;

import androidx.annotation.Nullable;

/**
 * Whether the user agreed that AI features may send their data to Google Gemini. Nothing is sent
 * without an explicit yes: GeminiRepository refuses every call otherwise.
 *
 * <p>Kept in vital_prefs with the account's other settings, so it is erased on log out and the next
 * person is asked again.
 */
public final class AiConsent {

    public enum State { UNKNOWN, ALLOWED, DECLINED }

    static final String PREFS = "vital_prefs";
    static final String KEY = "ai_consent";

    private AiConsent() {
    }

    public static State get(Context context) {
        return parse(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null));
    }

    public static void set(Context context, State state) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, state.name()).apply();
    }

    public static boolean isAllowed(Context context) {
        return allows(get(context));
    }

    static State parse(@Nullable String stored) {
        if (stored != null) {
            for (State s : State.values()) if (s.name().equals(stored)) return s;
        }
        return State.UNKNOWN;
    }

    static boolean allows(State state) {
        return state == State.ALLOWED;
    }

    /**
     * Ask without being prompted by a tap only once, and only when a key is set: before that nothing
     * can be sent, and after "Not now" the question returns only when the user taps an AI feature.
     */
    public static boolean askOnStart(State state, boolean hasKey) {
        return state == State.UNKNOWN && hasKey;
    }
}
