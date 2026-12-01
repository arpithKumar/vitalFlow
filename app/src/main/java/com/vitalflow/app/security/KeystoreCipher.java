package com.vitalflow.app.security;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * AES-256-GCM with a key that lives in the Android Keystore: it is created there, never leaves it, and
 * is not part of any backup. Stored form: "v1:" + Base64(12-byte IV + ciphertext with tag).
 *
 * <p>Replaces androidx.security's EncryptedSharedPreferences, which is deprecated.
 */
public final class KeystoreCipher implements SecretCipher {

    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "vitalflow_secrets_v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String VERSION = "v1:";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    @Override
    public String encrypt(String plaintext) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, key()); // the Keystore picks a random IV
        byte[] iv = cipher.getIV();
        byte[] sealed = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
        byte[] out = ByteBuffer.allocate(iv.length + sealed.length).put(iv).put(sealed).array();
        return VERSION + Base64.encodeToString(out, Base64.NO_WRAP);
    }

    @Override
    public String decrypt(String stored) throws GeneralSecurityException {
        if (!stored.startsWith(VERSION)) throw new GeneralSecurityException("unknown format");
        byte[] in;
        try {
            in = Base64.decode(stored.substring(VERSION.length()), Base64.NO_WRAP);
        } catch (IllegalArgumentException e) {
            throw new GeneralSecurityException("not Base64", e);
        }
        if (in.length <= IV_BYTES) throw new GeneralSecurityException("too short");
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, existingKey(), new GCMParameterSpec(TAG_BITS, in, 0, IV_BYTES));
        byte[] plain = cipher.doFinal(in, IV_BYTES, in.length - IV_BYTES);
        return new String(plain, StandardCharsets.UTF_8);
    }

    private static SecretKey existingKey() throws GeneralSecurityException {
        SecretKey key = loadKey();
        if (key == null) throw new GeneralSecurityException("no key");
        return key;
    }

    private static synchronized SecretKey key() throws GeneralSecurityException {
        SecretKey key = loadKey();
        if (key != null) return key;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }

    private static SecretKey loadKey() throws GeneralSecurityException {
        try {
            KeyStore keyStore = KeyStore.getInstance(KEYSTORE);
            keyStore.load(null);
            return (SecretKey) keyStore.getKey(KEY_ALIAS, null);
        } catch (java.io.IOException e) {
            throw new GeneralSecurityException("keystore unavailable", e);
        }
    }
}
