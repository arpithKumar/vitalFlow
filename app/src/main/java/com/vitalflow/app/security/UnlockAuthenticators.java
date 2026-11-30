package com.vitalflow.app.security;

import static androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG;
import static androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK;
import static androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL;

import android.os.Build;

/** What the unlock prompt may accept: a biometric, or the screen lock (PIN, pattern, password). */
public final class UnlockAuthenticators {

    private UnlockAuthenticators() {
    }

    /**
     * androidx.biometric rejects {@code BIOMETRIC_STRONG | DEVICE_CREDENTIAL} on Android 9 and 10, so
     * those two versions accept any enrolled biometric together with the screen lock.
     */
    public static int forSdk(int sdkInt) {
        if (sdkInt == Build.VERSION_CODES.P || sdkInt == Build.VERSION_CODES.Q) {
            return BIOMETRIC_WEAK | DEVICE_CREDENTIAL;
        }
        return BIOMETRIC_STRONG | DEVICE_CREDENTIAL;
    }
}
