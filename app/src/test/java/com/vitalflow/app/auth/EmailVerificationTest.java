package com.vitalflow.app.auth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Set;

/** Who has to confirm their email before using the app. */
public class EmailVerificationTest {

    private static final Set<String> NONE = Set.of();

    @Test
    public void passwordAccount_notVerified_mustVerify() {
        assertTrue(EmailVerification.isRequired(true, false, "a@example.com", NONE));
    }

    @Test
    public void passwordAccount_verified_mayContinue() {
        assertFalse(EmailVerification.isRequired(true, true, "a@example.com", NONE));
    }

    @Test
    public void googleAccount_mayContinue() {
        // Google has verified the address already.
        assertFalse(EmailVerification.isRequired(false, false, "a@gmail.com", NONE));
    }

    @Test
    public void exemptTestAccount_mayContinue_whateverTheCase() {
        assertFalse(EmailVerification.isRequired(true, false, "Test1@Test.com", Set.of("test1@test.com")));
    }

    @Test
    public void parseExempt_commaSeparated_trimmedAndLowerCased() {
        assertEquals(Set.of("test1@test.com", "qa@example.com"),
                EmailVerification.parseExempt(" Test1@test.com , qa@example.com,,"));
    }

    @Test
    public void parseExempt_empty_none() {
        assertEquals(NONE, EmailVerification.parseExempt(""));
        assertEquals(NONE, EmailVerification.parseExempt(null));
    }
}
