package com.vitalflow.app.auth;

import static org.junit.Assert.assertEquals;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;

import org.junit.Test;

public class ResetOutcomeTest {

    @Test
    public void success_isSent() {
        assertEquals(ResetOutcome.SENT, ResetOutcome.of(null));
    }

    @Test
    public void unknownAccount_looksSent_soEmailsCannotBeProbed() {
        assertEquals(ResetOutcome.SENT,
                ResetOutcome.of(new FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "x")));
    }

    @Test
    public void problemsTheUserCanFix_areShown() {
        assertEquals(ResetOutcome.NO_INTERNET, ResetOutcome.of(new FirebaseNetworkException("x")));
        assertEquals(ResetOutcome.TOO_MANY_ATTEMPTS, ResetOutcome.of(new FirebaseTooManyRequestsException("x")));
        assertEquals(ResetOutcome.ACCOUNT_DISABLED,
                ResetOutcome.of(new FirebaseAuthInvalidUserException("ERROR_USER_DISABLED", "x")));
    }

    @Test
    public void anyOtherError_isAFailure_notAFakeSuccess() {
        assertEquals(ResetOutcome.FAILED, ResetOutcome.of(new IllegalStateException("x")));
    }
}
