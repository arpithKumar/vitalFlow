package com.vitalflow.app.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

/** The app's notification categories. Android fixes a category's sound and vibration once created. */
public class NotificationChannelsTest {

    @Test
    public void medicationReminders_vibrate() {
        assertTrue(NotificationChannels.MEDS.vibrates);
    }

    @Test
    public void waterReminders_vibrate() {
        assertTrue(NotificationChannels.WATER.vibrates);
    }

    @Test
    public void downloadProgress_doesNotVibrate() {
        assertFalse(NotificationChannels.DOWNLOADS.vibrates);
    }

    @Test
    public void backupMessages_areQuiet() {
        assertFalse(NotificationChannels.BACKUP.vibrates);
        assertTrue(NotificationChannels.ALL.contains(NotificationChannels.BACKUP));
    }

    @Test
    public void retiredIds_areNotReused() {
        // A reused id would keep the old, silent settings on phones that already have it.
        for (NotificationChannels.Spec spec : NotificationChannels.ALL) {
            assertFalse(spec.id, NotificationChannels.RETIRED_IDS.contains(spec.id));
        }
    }

    @Test
    public void ids_areUnique() {
        Set<String> ids = new HashSet<>();
        for (NotificationChannels.Spec spec : NotificationChannels.ALL) {
            assertTrue(spec.id, ids.add(spec.id));
        }
    }
}
