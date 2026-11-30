package com.vitalflow.app.security;

import static org.junit.Assert.assertEquals;

import android.content.pm.ActivityInfo;

import org.junit.Test;

/** Which way up the screen may be while the app lock is in play. */
public class LockOrientationTest {

    @Test
    public void forState_lockScreenShown_portrait() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, LockOrientation.forState(true, false));
    }

    @Test
    public void forState_promptOpenWithoutTheLockScreen_portrait() {
        // The confirmation in Settings: no lock screen, but Android's PIN screen is up.
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, LockOrientation.forState(false, true));
    }

    @Test
    public void forState_lockScreenAndPrompt_portrait() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, LockOrientation.forState(true, true));
    }

    @Test
    public void forState_neither_leftToTheSystem() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, LockOrientation.forState(false, false));
    }
}
