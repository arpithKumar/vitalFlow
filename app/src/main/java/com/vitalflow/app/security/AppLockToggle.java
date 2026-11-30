package com.vitalflow.app.security;

/** Decides what has to happen when the user flips the app-lock switch in Settings. */
public final class AppLockToggle {

    public enum Step {
        /** Ask for a fingerprint, face or the screen lock, and apply only if that succeeds. */
        CONFIRM_IDENTITY,
        /** Apply the change straight away. */
        APPLY_NOW,
        /** Refuse: the phone needs a screen lock before the app lock can mean anything. */
        NEEDS_SCREEN_LOCK
    }

    private AppLockToggle() {
    }

    public static Step stepFor(boolean turnOn, boolean deviceHasScreenLock) {
        if (deviceHasScreenLock) {
            return Step.CONFIRM_IDENTITY;
        }
        // Without a screen lock nobody can confirm anything: switching off must stay possible.
        return turnOn ? Step.NEEDS_SCREEN_LOCK : Step.APPLY_NOW;
    }
}
