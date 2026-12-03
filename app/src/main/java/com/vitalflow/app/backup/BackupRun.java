package com.vitalflow.app.backup;

/** What a scheduled backup does when its time comes. */
public final class BackupRun {

    public enum Step {
        /** Not signed in: there is no account to back up to. */
        SKIP,
        /** No internet: say so, and offer a backup once the phone is back online. */
        WAIT_FOR_NETWORK,
        BACK_UP
    }

    private BackupRun() {
    }

    public static Step next(boolean signedIn, boolean online) {
        if (!signedIn) return Step.SKIP;
        return online ? Step.BACK_UP : Step.WAIT_FOR_NETWORK;
    }
}
