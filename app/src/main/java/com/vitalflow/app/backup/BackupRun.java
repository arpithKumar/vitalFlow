package com.vitalflow.app.backup;

/** What a scheduled backup does when its time comes. */
public final class BackupRun {

    public enum Step {
        /** Not signed in: there is no account to back up to. */
        SKIP,
        /** No internet: say so; the backup runs by itself once the phone is back online. */
        WAIT_FOR_NETWORK,
        BACK_UP
    }

    /** What to do when a backup did not finish. */
    public enum AfterFailure { RETRY, REPORT }

    /** Retries left before the person hears about it: two more tries, minutes apart. */
    static final int MAX_ATTEMPTS = 3;

    private BackupRun() {
    }

    /** {@code attempt} counts from 0 (WorkManager's run attempt count). */
    public static AfterFailure afterFailure(int attempt) {
        return attempt + 1 < MAX_ATTEMPTS ? AfterFailure.RETRY : AfterFailure.REPORT;
    }

    public static Step next(boolean signedIn, boolean online) {
        if (!signedIn) return Step.SKIP;
        return online ? Step.BACK_UP : Step.WAIT_FOR_NETWORK;
    }
}
