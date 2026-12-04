package com.vitalflow.app.utils;

import android.os.SystemClock;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * Tells the main screen that the user just asked for something that needs the internet (an AI
 * feature, a sync, pull to refresh). If the phone is offline, the screen briefly shows the
 * offline notice; otherwise nothing happens. Safe to call from any thread.
 */
public final class ConnectionNotice {

    /** A request older than this is not shown (LiveData hands its last value to new observers). */
    private static final long FRESH_MS = 1000;

    private static final MutableLiveData<Long> NEEDED = new MutableLiveData<>();

    private ConnectionNotice() {
    }

    public static void internetNeeded() {
        NEEDED.postValue(SystemClock.elapsedRealtime());
    }

    /** When something last needed the internet ({@link SystemClock#elapsedRealtime()}). */
    public static LiveData<Long> requests() {
        return NEEDED;
    }

    /** Whether a request time from {@link #requests()} is new enough to show. */
    public static boolean isFresh(Long requestedAt) {
        return requestedAt != null && SystemClock.elapsedRealtime() - requestedAt < FRESH_MS;
    }
}
