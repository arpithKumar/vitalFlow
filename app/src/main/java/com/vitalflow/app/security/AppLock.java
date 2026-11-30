package com.vitalflow.app.security;

import java.util.function.LongSupplier;

/**
 * Decides when the app lock has to be asked for, and when the unlock prompt may open by itself.
 *
 * <p>One instance lives as long as the process. A new process therefore starts locked, and an activity
 * that is recreated (rotation, theme change) keeps the current state. Whether the user switched the lock
 * on at all is not this class's business.
 */
public class AppLock {

    /** Short trips to another app (camera, photo picker, share sheet) do not lock the app. */
    public static final long RELOCK_AFTER_MS = 30_000L;

    private static final long NOT_AWAY = -1L;

    private final LongSupplier elapsedRealtime;
    private boolean unlocked;
    private boolean promptShowing;
    private Boolean confirming; // the app-lock setting the open prompt confirms, null for an unlock
    private boolean autoPromptPending = true;
    private boolean inBackground;
    private long leftAt = NOT_AWAY;

    /** @param elapsedRealtime a monotonic clock in milliseconds that also runs while the device sleeps */
    public AppLock(LongSupplier elapsedRealtime) {
        this.elapsedRealtime = elapsedRealtime;
    }

    public boolean isLocked() {
        return !unlocked;
    }

    /** True while an unlock or confirmation prompt is open. */
    public boolean isPromptShowing() {
        return promptShowing;
    }

    /** True when the prompt should open by itself. After a dismissed prompt the user asks for it again. */
    public boolean shouldAutoPrompt() {
        return !unlocked && !promptShowing && autoPromptPending;
    }

    public void onPromptShown() {
        promptShowing = true;
        autoPromptPending = false;
        confirming = null;
    }

    /** A prompt opened to confirm switching the app lock: its success applies {@code newSetting}. */
    public void onConfirmationShown(boolean newSetting) {
        onPromptShown();
        confirming = newSetting;
    }

    /** The prompt closed without unlocking: cancelled, failed too often, or taken away by the system. */
    public void onPromptDismissed() {
        promptShowing = false;
        confirming = null;
        // Cancelled because the user left the app: ask again when they come back.
        if (inBackground) {
            autoPromptPending = true;
        }
    }

    /** @return the app-lock setting the user just confirmed, or null if the prompt only unlocked */
    public Boolean onPromptSucceeded() {
        Boolean confirmed = confirming;
        onUnlocked();
        return confirmed;
    }

    public void onUnlocked() {
        unlocked = true;
        promptShowing = false;
        autoPromptPending = false;
        confirming = null;
        leftAt = NOT_AWAY;
    }

    /** The app left the foreground. Do not call this for a configuration change. */
    public void onAppBackgrounded() {
        inBackground = true;
        // While locked, a showing prompt can stop the app with its own PIN screen, which is not an
        // absence. While unlocked (a confirmation in Settings) the time away counts as usual.
        if (!promptShowing || unlocked) {
            leftAt = elapsedRealtime.getAsLong();
        }
    }

    public void onAppForegrounded() {
        inBackground = false;
        if (leftAt == NOT_AWAY) {
            return;
        }
        boolean awayTooLong = elapsedRealtime.getAsLong() - leftAt >= RELOCK_AFTER_MS;
        leftAt = NOT_AWAY;
        if (awayTooLong) {
            unlocked = false;
        }
        autoPromptPending = !unlocked;
    }
}
