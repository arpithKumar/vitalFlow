package com.vitalflow.app.security;

import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import java.security.GeneralSecurityException;

/**
 * Keeps secrets (such as the Gemini API key) in SharedPreferences, only ever in encrypted form.
 *
 * <p>If a secret cannot be encrypted, nothing is stored: there is no plain-text fallback. If a stored
 * value cannot be decrypted (for example after the device's secure storage was reset), it is dropped
 * and the user is asked for it again.
 */
public class SecretStore {

    private final SharedPreferences prefs;
    private final SecretCipher cipher;

    public SecretStore(SharedPreferences prefs, SecretCipher cipher) {
        this.prefs = prefs;
        this.cipher = cipher;
    }

    /** @return the secret, or null if none is stored or it can no longer be read */
    @Nullable
    public String get(String name) {
        String stored = prefs.getString(name, null);
        if (stored == null) return null;
        try {
            return cipher.decrypt(stored);
        } catch (GeneralSecurityException | RuntimeException e) {
            prefs.edit().remove(name).apply();
            return null;
        }
    }

    /**
     * Stores the secret, or removes it when {@code value} is null or empty.
     *
     * @return false if it could not be encrypted; then any earlier value is left as it was
     */
    public boolean put(String name, @Nullable String value) {
        if (value == null || value.isEmpty()) {
            prefs.edit().remove(name).apply();
            return true;
        }
        String encrypted;
        try {
            encrypted = cipher.encrypt(value);
        } catch (GeneralSecurityException | RuntimeException e) {
            return false;
        }
        prefs.edit().putString(name, encrypted).apply();
        return true;
    }
}
