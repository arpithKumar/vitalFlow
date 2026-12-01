package com.vitalflow.app.data.account;

import androidx.annotation.Nullable;

/**
 * Whose data is on this phone. Sign-in syncs by downloading the account's backup and then uploading
 * everything stored locally, so data left by another account would be copied into this one. The owner
 * is recorded, and the phone is erased before a different account syncs.
 */
public final class LocalDataOwner {

    public enum Action {
        /** The data belongs to this account. */
        KEEP,
        /** Erase the phone's account data first. */
        WIPE,
        /** Record the signed-in account as the owner; nothing to erase. */
        ADOPT
    }

    private LocalDataOwner() {
    }

    /**
     * A sign-in on the login screen. An unknown owner means the phone was logged out (already empty),
     * freshly installed (empty), or used by a version that did not record owners: erasing is safe in
     * the first two cases and necessary in the last.
     */
    public static Action onSignIn(@Nullable String owner, String uid) {
        return uid.equals(owner) ? Action.KEEP : Action.WIPE;
    }

    /** App start. Someone signed in before owners were recorded keeps their data. */
    public static Action onAppStart(@Nullable String owner, @Nullable String uid) {
        if (uid == null) return Action.KEEP;
        return owner == null ? Action.ADOPT : Action.KEEP;
    }
}
