package com.vitalflow.app.enums;

/** Where the app starts: onboarding the first time, then sign-in or Home. */
public enum AppState {

    FIRST_RUN,
    LOGGED_IN,
    LOGGED_OUT;

    public static AppState of(boolean firstRun, boolean signedIn) {
        if (firstRun) return FIRST_RUN;
        return signedIn ? LOGGED_IN : LOGGED_OUT;
    }
}
