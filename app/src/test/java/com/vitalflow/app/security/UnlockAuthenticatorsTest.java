package com.vitalflow.app.security;

import static androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG;
import static androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK;
import static androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * androidx.biometric does not support {@code BIOMETRIC_STRONG | DEVICE_CREDENTIAL} on API 28 and 29.
 * Asking for it there fails, and the app lock must not silently stop working on those versions.
 */
public class UnlockAuthenticatorsTest {

    @Test
    public void forSdk_android9_usesWeakBiometricOrScreenLock() {
        assertEquals(BIOMETRIC_WEAK | DEVICE_CREDENTIAL, UnlockAuthenticators.forSdk(28));
    }

    @Test
    public void forSdk_android10_usesWeakBiometricOrScreenLock() {
        assertEquals(BIOMETRIC_WEAK | DEVICE_CREDENTIAL, UnlockAuthenticators.forSdk(29));
    }

    @Test
    public void forSdk_android8_usesStrongBiometricOrScreenLock() {
        assertEquals(BIOMETRIC_STRONG | DEVICE_CREDENTIAL, UnlockAuthenticators.forSdk(26));
        assertEquals(BIOMETRIC_STRONG | DEVICE_CREDENTIAL, UnlockAuthenticators.forSdk(27));
    }

    @Test
    public void forSdk_android11AndNewer_usesStrongBiometricOrScreenLock() {
        assertEquals(BIOMETRIC_STRONG | DEVICE_CREDENTIAL, UnlockAuthenticators.forSdk(30));
        assertEquals(BIOMETRIC_STRONG | DEVICE_CREDENTIAL, UnlockAuthenticators.forSdk(37));
    }
}
