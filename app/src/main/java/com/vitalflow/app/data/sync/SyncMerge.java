package com.vitalflow.app.data.sync;

import androidx.annotation.Nullable;

import java.util.HashSet;
import java.util.Set;

/**
 * Decides what happens to one record downloaded from the cloud: the newer change wins, whichever
 * phone made it. A deletion counts as a change at the time it was made.
 */
public final class SyncMerge {

    public enum Action {
        /** Write the cloud copy to this phone (it is newer, or this phone does not have the record). */
        SAVE_CLOUD_COPY,
        /** This phone's copy is newer: keep it; it is uploaded later in the same sync. */
        KEEP_PHONE_COPY,
        /** It was deleted on another phone after it last changed here. */
        DELETE_ON_PHONE,
        /** Nothing to do (deleted everywhere, or deleted here after the cloud copy changed). */
        NOTHING
    }

    private SyncMerge() {
    }

    /**
     * @param phoneUpdatedAt when this phone's copy last changed, or null if the phone has no copy
     * @param phoneDeletedAt when it was deleted on this phone (not yet uploaded), or null
     * @param cloudUpdatedAt when the cloud copy last changed
     * @param cloudDeleted   whether the cloud copy is a deletion marker
     */
    public static Action decide(@Nullable Long phoneUpdatedAt, @Nullable Long phoneDeletedAt,
                                long cloudUpdatedAt, boolean cloudDeleted) {
        if (phoneDeletedAt != null && phoneDeletedAt >= cloudUpdatedAt) return Action.NOTHING;
        if (cloudDeleted) {
            if (phoneUpdatedAt == null) return Action.NOTHING;
            return phoneUpdatedAt <= cloudUpdatedAt ? Action.DELETE_ON_PHONE : Action.KEEP_PHONE_COPY;
        }
        if (phoneUpdatedAt == null) return Action.SAVE_CLOUD_COPY;
        return cloudUpdatedAt > phoneUpdatedAt ? Action.SAVE_CLOUD_COPY : Action.KEEP_PHONE_COPY;
    }

    /**
     * After downloading the whole backup: records on this phone that the backup does not have at all
     * (not even as a deletion marker). They were lost from the backup, so they go up again.
     */
    public static Set<String> missingInCloud(Set<String> phoneIds, Set<String> cloudIds) {
        Set<String> missing = new HashSet<>(phoneIds);
        missing.removeAll(cloudIds);
        return missing;
    }
}
