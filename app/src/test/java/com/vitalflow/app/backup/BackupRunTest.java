package com.vitalflow.app.backup;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class BackupRunTest {

    @Test
    public void signedOutHasNothingToBackUp() {
        assertEquals(BackupRun.Step.SKIP, BackupRun.next(false, true));
        assertEquals(BackupRun.Step.SKIP, BackupRun.next(false, false));
    }

    @Test
    public void offlineWaitsForTheNetwork() {
        assertEquals(BackupRun.Step.WAIT_FOR_NETWORK, BackupRun.next(true, false));
    }

    @Test
    public void onlineBacksUp() {
        assertEquals(BackupRun.Step.BACK_UP, BackupRun.next(true, true));
    }

    @Test
    public void aFailedBackup_isTriedTwiceMore_thenReported() {
        assertEquals(BackupRun.AfterFailure.RETRY, BackupRun.afterFailure(0));
        assertEquals(BackupRun.AfterFailure.RETRY, BackupRun.afterFailure(1));
        assertEquals(BackupRun.AfterFailure.REPORT, BackupRun.afterFailure(2));
        assertEquals(BackupRun.AfterFailure.REPORT, BackupRun.afterFailure(5));
    }
}
