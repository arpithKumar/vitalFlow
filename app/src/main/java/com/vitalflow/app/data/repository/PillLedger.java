package com.vitalflow.app.data.repository;

/**
 * Remembers, per medication and day, how many doses were taken with no pills left, so un-taking
 * one of them doesn't add a pill that was never used. Kept on the phone only.
 */
public class PillLedger {

    /** Where the counts are kept (SharedPreferences in the app, a map in tests). */
    public interface Store {
        int get(String key);

        void put(String key, int value);
    }

    private final Store store;

    public PillLedger(Store store) {
        this.store = store;
    }

    public synchronized void takenWithoutPill(String medId, String day) {
        String key = key(medId, day);
        store.put(key, store.get(key) + 1);
    }

    /** True when the dose being un-taken used a pill (so the pill goes back). */
    public synchronized boolean untakeUsedPill(String medId, String day) {
        String key = key(medId, day);
        int withoutPill = store.get(key);
        if (withoutPill <= 0) return true;
        store.put(key, withoutPill - 1);
        return false;
    }

    private static String key(String medId, String day) {
        return "nopill_" + day + "_" + medId;
    }
}
