package com.vitalflow.app.security;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** What has to happen when the user flips the app-lock switch in Settings. */
public class AppLockToggleTest {

    @Test
    public void stepFor_turningOnWithAScreenLock_asksToConfirmIdentity() {
        assertEquals(AppLockToggle.Step.CONFIRM_IDENTITY, AppLockToggle.stepFor(true, true));
    }

    @Test
    public void stepFor_turningOffWithAScreenLock_asksToConfirmIdentity() {
        assertEquals(AppLockToggle.Step.CONFIRM_IDENTITY, AppLockToggle.stepFor(false, true));
    }

    @Test
    public void stepFor_turningOnWithoutAScreenLock_asksForOneFirst() {
        // The lock would protect nothing: there is no PIN, pattern or fingerprint to ask for.
        assertEquals(AppLockToggle.Step.NEEDS_SCREEN_LOCK, AppLockToggle.stepFor(true, false));
    }

    @Test
    public void stepFor_turningOffWithoutAScreenLock_appliesWithoutAsking() {
        // The screen lock was removed after the app lock was switched on; nobody could confirm.
        assertEquals(AppLockToggle.Step.APPLY_NOW, AppLockToggle.stepFor(false, false));
    }
}
