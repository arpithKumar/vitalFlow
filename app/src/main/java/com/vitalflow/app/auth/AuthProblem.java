package com.vitalflow.app.auth;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.vitalflow.app.R;

/** A Firebase sign-in or sign-up error, as something the user can act on. Never shows raw messages. */
public enum AuthProblem {
    // Wrong password and unknown email share a message, so the form does not reveal who has an account.
    WRONG_EMAIL_OR_PASSWORD(R.string.auth_error_wrong_credentials),
    ACCOUNT_DISABLED(R.string.auth_error_disabled),
    EMAIL_IN_USE(R.string.auth_error_email_in_use),
    WEAK_PASSWORD(R.string.auth_error_weak_password),
    NO_INTERNET(R.string.auth_error_no_internet),
    TOO_MANY_ATTEMPTS(R.string.auth_error_too_many_attempts),
    UNKNOWN(R.string.auth_error_unknown);

    @StringRes
    public final int message;

    AuthProblem(@StringRes int message) {
        this.message = message;
    }

    public static AuthProblem from(@Nullable Exception e) {
        if (e instanceof FirebaseNetworkException) return NO_INTERNET;
        if (e instanceof FirebaseTooManyRequestsException) return TOO_MANY_ATTEMPTS;
        if (e instanceof FirebaseAuthUserCollisionException) return EMAIL_IN_USE;
        // Before the general credentials case: weak password is a subclass of it.
        if (e instanceof FirebaseAuthWeakPasswordException) return WEAK_PASSWORD;
        if (e instanceof FirebaseAuthInvalidCredentialsException) return WRONG_EMAIL_OR_PASSWORD;
        if (e instanceof FirebaseAuthInvalidUserException) {
            String code = ((FirebaseAuthInvalidUserException) e).getErrorCode();
            return "ERROR_USER_DISABLED".equals(code) ? ACCOUNT_DISABLED : WRONG_EMAIL_OR_PASSWORD;
        }
        return UNKNOWN;
    }
}
