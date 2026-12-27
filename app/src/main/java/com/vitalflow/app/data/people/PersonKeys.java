package com.vitalflow.app.data.people;

import androidx.annotation.Nullable;

/**
 * Ids of day records (water and mood, cycle days) in the backup. Your own days keep their old id,
 * the date, so earlier backups still restore; someone else's are "person~date".
 */
public final class PersonKeys {

    private static final char SEPARATOR = '~';

    private PersonKeys() {
    }

    public static String docId(@Nullable String personId, String date) {
        return personId == null || personId.isEmpty() ? date : personId + SEPARATOR + date;
    }

    public static String personOf(String docId) {
        int i = docId.lastIndexOf(SEPARATOR);
        return i < 0 ? Person.YOU : docId.substring(0, i);
    }

    public static String dateOf(String docId) {
        int i = docId.lastIndexOf(SEPARATOR);
        return i < 0 ? docId : docId.substring(i + 1);
    }
}
