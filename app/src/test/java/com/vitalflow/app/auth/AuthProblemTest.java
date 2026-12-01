package com.vitalflow.app.auth;

import static org.junit.Assert.assertEquals;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;

import org.junit.Test;

/** Firebase errors become a short message the user can act on. */
public class AuthProblemTest {

    @Test
    public void wrongPasswordOrUnknownEmail_sameMessage() {
        // Saying which one was wrong would tell anyone which emails have an account.
        assertEquals(AuthProblem.WRONG_EMAIL_OR_PASSWORD, AuthProblem.from(
                new FirebaseAuthInvalidCredentialsException("ERROR_INVALID_CREDENTIAL", "x")));
        assertEquals(AuthProblem.WRONG_EMAIL_OR_PASSWORD, AuthProblem.from(
                new FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "x")));
    }

    @Test
    public void disabledAccount() {
        assertEquals(AuthProblem.ACCOUNT_DISABLED, AuthProblem.from(
                new FirebaseAuthInvalidUserException("ERROR_USER_DISABLED", "x")));
    }

    @Test
    public void emailAlreadyRegistered() {
        assertEquals(AuthProblem.EMAIL_IN_USE, AuthProblem.from(
                new FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "x")));
    }

    @Test
    public void weakPassword_checkedBeforeTheGeneralCredentialsCase() {
        assertEquals(AuthProblem.WEAK_PASSWORD, AuthProblem.from(
                new FirebaseAuthWeakPasswordException("ERROR_WEAK_PASSWORD", "x", "too short")));
    }

    @Test
    public void noInternet() {
        assertEquals(AuthProblem.NO_INTERNET, AuthProblem.from(new FirebaseNetworkException("x")));
    }

    @Test
    public void tooManyAttempts() {
        assertEquals(AuthProblem.TOO_MANY_ATTEMPTS, AuthProblem.from(new FirebaseTooManyRequestsException("x")));
    }

    @Test
    public void anythingElse_orNull_generic() {
        assertEquals(AuthProblem.UNKNOWN, AuthProblem.from(new IllegalStateException("x")));
        assertEquals(AuthProblem.UNKNOWN, AuthProblem.from(null));
    }
}
