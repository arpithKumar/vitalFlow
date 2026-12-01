package com.vitalflow.app.security;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.security.GeneralSecurityException;

/** The real Android Keystore, which JVM tests cannot reach. */
@RunWith(AndroidJUnit4.class)
public class KeystoreCipherInstrumentedTest {

    private final KeystoreCipher cipher = new KeystoreCipher();

    @Test
    public void decrypt_ofEncrypt_returnsTheOriginal() throws Exception {
        String secret = "AIza-test-value-ünïcode";

        assertEquals(secret, cipher.decrypt(cipher.encrypt(secret)));
    }

    @Test
    public void encrypt_doesNotContainThePlaintext() throws Exception {
        String stored = cipher.encrypt("AIza-test-value");

        assertTrue(stored.startsWith("v1:"));
        assertFalse(stored.contains("AIza-test-value"));
    }

    @Test
    public void encrypt_twice_givesDifferentResults() throws Exception {
        // A fresh IV each time: equal secrets must not look equal when stored.
        assertNotEquals(cipher.encrypt("same"), cipher.encrypt("same"));
    }

    @Test(expected = GeneralSecurityException.class)
    public void decrypt_tamperedValue_fails() throws Exception {
        String stored = cipher.encrypt("AIza-test-value");
        char last = stored.charAt(stored.length() - 2);
        cipher.decrypt(stored.substring(0, stored.length() - 2) + (last == 'A' ? 'B' : 'A') + stored.charAt(stored.length() - 1));
    }
}
