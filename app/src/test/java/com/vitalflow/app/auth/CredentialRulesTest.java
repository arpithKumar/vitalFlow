package com.vitalflow.app.auth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** What the login screen accepts before it asks Firebase. */
public class CredentialRulesTest {

    @Test
    public void isValidEmail_ordinaryAddresses_true() {
        assertTrue(CredentialRules.isValidEmail("name@example.com"));
        assertTrue(CredentialRules.isValidEmail("first.last+tag@sub.example.co.uk"));
    }

    @Test
    public void isValidEmail_surroundingSpaces_true() {
        // People paste addresses with a trailing space; the screen trims the email (never the password).
        assertTrue(CredentialRules.isValidEmail("  name@example.com "));
    }

    @Test
    public void isValidEmail_malformed_false() {
        assertFalse(CredentialRules.isValidEmail(""));
        assertFalse(CredentialRules.isValidEmail("name"));
        assertFalse(CredentialRules.isValidEmail("name@"));
        assertFalse(CredentialRules.isValidEmail("name@example"));
        assertFalse(CredentialRules.isValidEmail("@example.com"));
        assertFalse(CredentialRules.isValidEmail("na me@example.com"));
        assertFalse(CredentialRules.isValidEmail("name@@example.com"));
        assertFalse(CredentialRules.isValidEmail(null));
    }

    @Test
    public void isLongEnough_eightCharacters_true() {
        assertTrue(CredentialRules.isLongEnough("walk2Wrk"));
        assertFalse(CredentialRules.isLongEnough("walk2Wr"));
    }

    @Test
    public void isLongEnough_countsSpaces() {
        // Passwords are taken exactly as typed.
        assertTrue(CredentialRules.isLongEnough("a b c d "));
    }

    @Test
    public void isCommon_wellKnownPasswords_true() {
        assertTrue(CredentialRules.isCommon("password"));
        assertTrue(CredentialRules.isCommon("12345678"));
        assertTrue(CredentialRules.isCommon("Password1"));
        assertTrue(CredentialRules.isCommon("QWERTY123"));
    }

    @Test
    public void isCommon_unusualPassword_false() {
        assertFalse(CredentialRules.isCommon("walk2Work-river"));
    }

    @Test
    public void newPasswordProblem_reportsTheFirstUnmetRule() {
        assertEquals(CredentialRules.PasswordProblem.TOO_SHORT, CredentialRules.newPasswordProblem("abc"));
        assertEquals(CredentialRules.PasswordProblem.TOO_COMMON, CredentialRules.newPasswordProblem("password1"));
        assertEquals(CredentialRules.PasswordProblem.NONE, CredentialRules.newPasswordProblem("walk2Work-river"));
    }
}
