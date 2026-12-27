package com.vitalflow.app.data.sync;

import static org.junit.Assert.assertEquals;

import com.vitalflow.app.data.sync.SyncMerge.Action;

import org.junit.Test;

import java.util.Set;

/** What to do with one record that came down from the cloud. Times are "last changed", in ms. */
public class SyncMergeTest {

    @Test
    public void notOnThisPhone_isAdded() {
        assertEquals(Action.SAVE_CLOUD_COPY, SyncMerge.decide(null, null, 100, false));
    }

    @Test
    public void cloudCopyNewer_replacesThePhonesCopy() {
        assertEquals(Action.SAVE_CLOUD_COPY, SyncMerge.decide(100L, null, 200, false));
    }

    @Test
    public void phoneCopyNewerOrSame_isKept_andUploadedLater() {
        // The old sync always let the cloud win, losing changes made since the last sync.
        assertEquals(Action.KEEP_PHONE_COPY, SyncMerge.decide(300L, null, 200, false));
        assertEquals(Action.KEEP_PHONE_COPY, SyncMerge.decide(200L, null, 200, false));
    }

    @Test
    public void deletedElsewhere_afterTheLastChangeHere_isDeletedHere() {
        assertEquals(Action.DELETE_ON_PHONE, SyncMerge.decide(100L, null, 200, true));
    }

    @Test
    public void deletedElsewhere_butChangedHereSince_isKept() {
        assertEquals(Action.KEEP_PHONE_COPY, SyncMerge.decide(300L, null, 200, true));
    }

    @Test
    public void deletedElsewhere_andNotOnThisPhone_isNothingToDo() {
        assertEquals(Action.NOTHING, SyncMerge.decide(null, null, 200, true));
    }

    @Test
    public void deletedHere_afterTheCloudChange_staysDeleted() {
        assertEquals(Action.NOTHING, SyncMerge.decide(null, 300L, 200, false));
    }

    @Test
    public void deletedHere_butChangedElsewhereSince_comesBack() {
        assertEquals(Action.SAVE_CLOUD_COPY, SyncMerge.decide(null, 100L, 200, false));
    }

    @Test
    public void recordsTheBackupLost_goUpAgain() {
        // The phone thinks a, b and c are backed up, but the backup only has a (and a deletion marker for d).
        assertEquals(Set.of("b", "c"), SyncMerge.missingInCloud(Set.of("a", "b", "c"), Set.of("a", "d")));
        assertEquals(Set.of(), SyncMerge.missingInCloud(Set.of("a"), Set.of("a", "b")));
    }
}
