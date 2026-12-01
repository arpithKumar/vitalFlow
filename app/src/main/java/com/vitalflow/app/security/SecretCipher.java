package com.vitalflow.app.security;

import java.security.GeneralSecurityException;

/** Turns a secret into text that is safe to store, and back. */
public interface SecretCipher {
    String encrypt(String plaintext) throws GeneralSecurityException;

    String decrypt(String stored) throws GeneralSecurityException;
}
