package com.vitalflow.app.security;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.Build;

import androidx.biometric.BiometricPrompt;

/** The phone's own protection (PIN, pattern, password, fingerprint or face) as the app lock uses it. */
public final class ScreenLock {

    private ScreenLock() {
    }

    /** True if the phone has a screen lock, without which there is nothing to ask the user for. */
    public static boolean isSet(Context context) {
        KeyguardManager keyguard = context.getSystemService(KeyguardManager.class);
        return keyguard != null && keyguard.isDeviceSecure();
    }

    /** A prompt that accepts a biometric or the screen lock on every supported Android version. */
    public static BiometricPrompt.PromptInfo promptInfo(CharSequence title, CharSequence subtitle) {
        return new BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(UnlockAuthenticators.forSdk(Build.VERSION.SDK_INT))
                .build();
    }
}
