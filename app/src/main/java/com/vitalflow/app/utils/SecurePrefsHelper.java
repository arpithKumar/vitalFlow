package com.vitalflow.app.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.Nullable;

import com.vitalflow.app.security.KeystoreCipher;
import com.vitalflow.app.security.SecretStore;

import java.security.KeyStore;

/**
 * The Gemini API key, kept encrypted with a Keystore key (see {@link KeystoreCipher}).
 *
 * <p>Two older forms are handled once: a plain-text key in {@code vital_prefs} is moved into the new
 * store, and the deprecated EncryptedSharedPreferences file and its master key are deleted. A key that
 * was only in that file cannot be read without the deprecated library, so the user enters it again.
 */
public final class SecurePrefsHelper {

    private static final String TAG = "SecurePrefsHelper";
    private static final String SECRETS_FILE = "vital_secrets";
    private static final String KEY_GEMINI_API_KEY = "user_gemini_key";
    private static final String LEGACY_PLAIN_FILE = "vital_prefs";
    private static final String LEGACY_ENCRYPTED_FILE = "secure_vital_prefs";
    private static final String LEGACY_MASTER_KEY = "_androidx_security_master_key_";

    private static volatile boolean legacyCleaned;

    private SecurePrefsHelper() {
    }

    @Nullable
    public static String getGeminiKey(Context context) {
        SecretStore store = store(context);
        cleanUpLegacy(context, store);
        return store.get(KEY_GEMINI_API_KEY);
    }

    /**
     * Saves the key, or clears it when {@code key} is null or empty.
     *
     * @return false if the device could not encrypt it; nothing was saved then
     */
    public static boolean setGeminiKey(Context context, @Nullable String key) {
        SecretStore store = store(context);
        cleanUpLegacy(context, store);
        return store.put(KEY_GEMINI_API_KEY, key);
    }

    /** Removes every stored secret (log out). The Keystore key stays; it protects nothing by itself. */
    public static void clearAll(Context context) {
        Context app = context.getApplicationContext();
        app.deleteSharedPreferences(SECRETS_FILE);
        app.deleteSharedPreferences(LEGACY_ENCRYPTED_FILE);
    }

    private static SecretStore store(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(SECRETS_FILE, Context.MODE_PRIVATE);
        return new SecretStore(prefs, new KeystoreCipher());
    }

    private static synchronized void cleanUpLegacy(Context context, SecretStore store) {
        if (legacyCleaned) return;
        Context app = context.getApplicationContext();

        SharedPreferences plain = app.getSharedPreferences(LEGACY_PLAIN_FILE, Context.MODE_PRIVATE);
        String plainKey = plain.getString(KEY_GEMINI_API_KEY, null);
        if (plainKey != null) {
            // Remove the plain-text copy only once it is safely encrypted.
            if (plainKey.isEmpty() || store.put(KEY_GEMINI_API_KEY, plainKey)) {
                plain.edit().remove(KEY_GEMINI_API_KEY).apply();
            }
        }

        app.deleteSharedPreferences(LEGACY_ENCRYPTED_FILE);
        try {
            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);
            if (keyStore.containsAlias(LEGACY_MASTER_KEY)) keyStore.deleteEntry(LEGACY_MASTER_KEY);
        } catch (Exception e) {
            Log.w(TAG, "Could not delete the old master key", e);
        }
        legacyCleaned = true;
    }
}
