package com.vitalflow.app.data.account;

import com.vitalflow.app.utils.AppLog;


import androidx.annotation.WorkerThread;

/**
 * Deletes an account: its cloud data, then its sign-in, then this phone's copy. The order matters:
 * cloud data can only be reached while signed in, and if anything before the last step fails, the
 * account stays usable so the user can try again instead of being left half-deleted.
 */
public final class AccountDeletion {

    public enum Result {
        /** Cloud data and sign-in are gone (the phone's copy too, or it is erased at the next sign-in). */
        DELETED,
        /** Nothing was deleted. */
        CLOUD_FAILED,
        /** The cloud data is gone, but the sign-in still exists; this phone's copy was kept. */
        SIGN_IN_FAILED
    }

    public interface Steps {
        void deleteCloudData() throws Exception;

        void deleteSignIn() throws Exception;

        void wipeThisPhone() throws Exception;
    }

    private AccountDeletion() {
    }

    @WorkerThread
    public static Result run(Steps steps) {
        try {
            steps.deleteCloudData();
        } catch (Exception e) {
            AppLog.error("AccountDeletion", "Cloud data not deleted", e);
            return Result.CLOUD_FAILED;
        }
        try {
            steps.deleteSignIn();
        } catch (Exception e) {
            AppLog.error("AccountDeletion", "Sign-in not deleted", e);
            return Result.SIGN_IN_FAILED;
        }
        try {
            steps.wipeThisPhone();
        } catch (Exception e) {
            // The owner check erases these leftovers before any other account syncs.
            AppLog.error("AccountDeletion", "Phone copy not erased", e);
        }
        return Result.DELETED;
    }
}
