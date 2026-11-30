package com.vitalflow.app.security;

import android.content.pm.ActivityInfo;

/**
 * The lock screen and Android's PIN screen stay upright: in landscape Android squeezes its PIN entry
 * into half of the screen. Everything else follows the phone.
 *
 * <p>Android 16 and newer ignores this on large screens (tablets, unfolded foldables).
 */
public final class LockOrientation {

    private LockOrientation() {
    }

    /** @return the orientation the activity should request, as an {@link ActivityInfo} constant */
    public static int forState(boolean lockScreenShown, boolean promptShowing) {
        return lockScreenShown || promptShowing
                ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
    }
}
