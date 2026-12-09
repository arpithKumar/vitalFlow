package com.vitalflow.app.security;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * After someone signs in (or signs up), Home offers once to turn on the app lock. It isn't offered
 * when the lock is already on or the phone has no fingerprint, face or screen lock; Settings → App
 * lock stays the place to change it.
 */
public final class AppLockOffer {

    private static final String PREFS = "vital_prefs";
    private static final String KEY_PENDING = "app_lock_offer_pending";
    private static final String KEY_LOCK = "biometric_enabled";

    private AppLockOffer() {
    }

    /** A sign-in just finished: Home may offer the lock. */
    public static void markPending(Context context) {
        prefs(context).edit().putBoolean(KEY_PENDING, true).apply();
    }

    /** Whether Home should offer the lock now. */
    public static boolean shouldOffer(Context context) {
        SharedPreferences p = prefs(context);
        return shouldOffer(p.getBoolean(KEY_PENDING, false), p.getBoolean(KEY_LOCK, false), ScreenLock.isSet(context));
    }

    static boolean shouldOffer(boolean pending, boolean lockOn, boolean phoneCanLock) {
        return pending && !lockOn && phoneCanLock;
    }

    /** Offered (whatever the answer): not again until the next sign-in. */
    public static void done(Context context) {
        prefs(context).edit().remove(KEY_PENDING).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
