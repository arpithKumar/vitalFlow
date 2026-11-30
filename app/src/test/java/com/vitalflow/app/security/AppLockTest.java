package com.vitalflow.app.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** When the app lock has to be asked for, and when the prompt may open by itself. */
public class AppLockTest {

    private long now = 1_000_000L;
    private final AppLock lock = new AppLock(() -> now);

    private void leaveTheAppFor(long millis) {
        lock.onAppBackgrounded();
        now += millis;
        lock.onAppForegrounded();
    }

    private void unlockThroughThePrompt() {
        lock.onPromptShown();
        lock.onUnlocked();
    }

    @Test
    public void isLocked_newProcess_true() {
        assertTrue(lock.isLocked());
    }

    @Test
    public void isLocked_afterUnlocking_false() {
        unlockThroughThePrompt();

        assertFalse(lock.isLocked());
    }

    @Test
    public void isLocked_backFromAShortTripToAnotherApp_false() {
        unlockThroughThePrompt();

        leaveTheAppFor(AppLock.RELOCK_AFTER_MS - 1);

        assertFalse(lock.isLocked());
    }

    @Test
    public void isLocked_awayForTheRelockTime_true() {
        unlockThroughThePrompt();

        leaveTheAppFor(AppLock.RELOCK_AFTER_MS);

        assertTrue(lock.isLocked());
    }

    @Test
    public void isLocked_foregroundedWithoutHavingLeft_false() {
        unlockThroughThePrompt();
        now += 10 * AppLock.RELOCK_AFTER_MS;

        lock.onAppForegrounded(); // for example the activity was recreated after a rotation

        assertFalse(lock.isLocked());
    }

    @Test
    public void isLocked_longAfterAShortTrip_false() {
        unlockThroughThePrompt();
        leaveTheAppFor(1);
        now += 10 * AppLock.RELOCK_AFTER_MS;

        lock.onAppForegrounded(); // the earlier trip must not be counted again

        assertFalse(lock.isLocked());
    }

    @Test
    public void isLocked_unlockedAgainAfterARelock_false() {
        unlockThroughThePrompt();
        leaveTheAppFor(AppLock.RELOCK_AFTER_MS);

        unlockThroughThePrompt();

        assertFalse(lock.isLocked());
    }

    @Test
    public void shouldAutoPrompt_newProcess_true() {
        assertTrue(lock.shouldAutoPrompt());
    }

    @Test
    public void shouldAutoPrompt_unlockedApp_false() {
        unlockThroughThePrompt();

        assertFalse(lock.shouldAutoPrompt());
    }

    @Test
    public void shouldAutoPrompt_whileThePromptIsShowing_false() {
        lock.onPromptShown();

        assertFalse(lock.shouldAutoPrompt());
    }

    @Test
    public void shouldAutoPrompt_afterThePromptWasDismissed_false() {
        lock.onPromptShown();

        lock.onPromptDismissed(); // the user taps Unlock to try again; no loop of prompts

        assertFalse(lock.shouldAutoPrompt());
        assertTrue(lock.isLocked());
    }

    @Test
    public void shouldAutoPrompt_comingBackToAStillLockedApp_true() {
        lock.onPromptShown();
        lock.onPromptDismissed();

        leaveTheAppFor(1);

        assertTrue(lock.shouldAutoPrompt());
    }

    @Test
    public void shouldAutoPrompt_promptCancelledBecauseTheUserLeft_true() {
        lock.onPromptShown();
        lock.onAppBackgrounded(); // Home button while the prompt is open
        lock.onPromptDismissed(); // Android cancels the prompt while the app is away

        lock.onAppForegrounded();

        assertTrue(lock.shouldAutoPrompt());
    }

    @Test
    public void shouldAutoPrompt_returningFromThePromptsOwnScreen_false() {
        // On some Android versions the PIN screen is a separate activity, so the app is stopped and
        // started again while the prompt is still waiting for its result.
        lock.onPromptShown();

        leaveTheAppFor(5 * AppLock.RELOCK_AFTER_MS);
        lock.onPromptDismissed();

        assertFalse(lock.shouldAutoPrompt());
    }

    @Test
    public void isLocked_slowPinEntryOnTheSeparateScreen_false() {
        lock.onPromptShown();
        leaveTheAppFor(5 * AppLock.RELOCK_AFTER_MS);

        lock.onUnlocked();

        assertFalse(lock.isLocked());
    }

    @Test
    public void isLocked_leftDuringAConfirmationInSettingsAndStayedAway_true() {
        // Settings asks to confirm identity while the app is unlocked. Walking away at that moment must
        // not leave the app open.
        unlockThroughThePrompt();
        lock.onPromptShown();

        leaveTheAppFor(AppLock.RELOCK_AFTER_MS);
        lock.onPromptDismissed();

        assertTrue(lock.isLocked());
    }

    @Test
    public void isLocked_slowConfirmationInSettingsThatSucceeds_false() {
        unlockThroughThePrompt();
        lock.onPromptShown();
        leaveTheAppFor(AppLock.RELOCK_AFTER_MS);

        lock.onUnlocked();

        assertFalse(lock.isLocked());
    }

    @Test
    public void isLocked_cancelledConfirmationInSettings_false() {
        unlockThroughThePrompt();
        lock.onPromptShown();

        lock.onPromptDismissed();

        assertFalse(lock.isLocked());
    }

    @Test
    public void isPromptShowing_whileThePromptIsOpen_true() {
        lock.onPromptShown();

        assertTrue(lock.isPromptShowing());
    }

    @Test
    public void isPromptShowing_afterThePromptWasDismissed_false() {
        lock.onPromptShown();

        lock.onPromptDismissed();

        assertFalse(lock.isPromptShowing());
    }

    @Test
    public void isPromptShowing_afterUnlocking_false() {
        unlockThroughThePrompt();

        assertFalse(lock.isPromptShowing());
    }

    @Test
    public void onPromptSucceeded_unlocks() {
        lock.onPromptShown();

        lock.onPromptSucceeded();

        assertFalse(lock.isLocked());
    }

    @Test
    public void onPromptSucceeded_afterAnUnlockPrompt_changesNoSetting() {
        lock.onPromptShown();

        assertNull(lock.onPromptSucceeded());
    }

    @Test
    public void onPromptSucceeded_afterConfirmingSwitchingOff_returnsOff() {
        unlockThroughThePrompt();
        lock.onConfirmationShown(false);

        assertEquals(Boolean.FALSE, lock.onPromptSucceeded());
    }

    @Test
    public void onPromptSucceeded_afterConfirmingSwitchingOn_returnsOn() {
        lock.onConfirmationShown(true);

        assertEquals(Boolean.TRUE, lock.onPromptSucceeded());
    }

    @Test
    public void onPromptSucceeded_aSecondTime_changesNoSetting() {
        lock.onConfirmationShown(true);
        lock.onPromptSucceeded();

        assertNull(lock.onPromptSucceeded());
    }

    @Test
    public void onPromptSucceeded_unlockingAfterACancelledConfirmation_changesNoSetting() {
        lock.onConfirmationShown(false);
        lock.onPromptDismissed();
        lock.onPromptShown();

        assertNull(lock.onPromptSucceeded());
    }

    @Test
    public void onPromptSucceeded_unlockingAfterLeavingDuringAConfirmation_changesNoSetting() {
        unlockThroughThePrompt();
        lock.onConfirmationShown(false);

        leaveTheAppFor(AppLock.RELOCK_AFTER_MS); // Android may drop the prompt without telling us
        lock.onPromptShown();

        assertNull(lock.onPromptSucceeded());
    }

    @Test
    public void isPromptShowing_duringAConfirmation_true() {
        lock.onConfirmationShown(true);

        assertTrue(lock.isPromptShowing());
    }
}
