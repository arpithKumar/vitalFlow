package com.vitalflow.app.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.security.GeneralSecurityException;

/** Secrets are kept only encrypted. If encryption is not possible, nothing is kept. */
public class SecretStoreTest {

    /** Reversible stand-in for the Keystore cipher; it can be told to fail. */
    private static final class FakeCipher implements SecretCipher {
        boolean broken;

        @Override public String encrypt(String plaintext) throws GeneralSecurityException {
            if (broken) throw new GeneralSecurityException("keystore unavailable");
            return "enc:" + new StringBuilder(plaintext).reverse();
        }

        @Override public String decrypt(String stored) throws GeneralSecurityException {
            if (broken || !stored.startsWith("enc:")) throw new GeneralSecurityException("cannot decrypt");
            return new StringBuilder(stored.substring(4)).reverse().toString();
        }
    }

    private final InMemoryPrefs prefs = new InMemoryPrefs();
    private final FakeCipher cipher = new FakeCipher();
    private final SecretStore store = new SecretStore(prefs, cipher);

    @Test
    public void get_afterPut_returnsTheValue() {
        assertTrue(store.put("api_key", "AIza-secret"));

        assertEquals("AIza-secret", store.get("api_key"));
    }

    @Test
    public void put_keepsOnlyTheEncryptedForm() {
        store.put("api_key", "AIza-secret");

        assertFalse(String.valueOf(prefs.values.get("api_key")).contains("AIza-secret"));
    }

    @Test
    public void put_whenEncryptionFails_returnsFalseAndKeepsNothing() {
        cipher.broken = true;

        assertFalse(store.put("api_key", "AIza-secret"));
        assertTrue(prefs.values.isEmpty());
    }

    @Test
    public void put_whenEncryptionFails_leavesAnEarlierValueAlone() {
        store.put("api_key", "first");
        cipher.broken = true;

        store.put("api_key", "second");
        cipher.broken = false;

        assertEquals("first", store.get("api_key"));
    }

    @Test
    public void get_nothingStored_null() {
        assertNull(store.get("api_key"));
    }

    @Test
    public void get_valueThatCannotBeDecrypted_nullAndDropsIt() {
        // For example the Keystore key was lost (device reset of secure storage).
        prefs.values.put("api_key", "garbage");

        assertNull(store.get("api_key"));
        assertFalse(prefs.contains("api_key"));
    }

    @Test
    public void put_emptyOrNull_removesTheValue() {
        store.put("api_key", "AIza-secret");

        assertTrue(store.put("api_key", ""));
        assertNull(store.get("api_key"));
        assertTrue(store.put("api_key", null));
        assertFalse(prefs.contains("api_key"));
    }
}
