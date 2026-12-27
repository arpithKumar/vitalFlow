package com.vitalflow.app.auth;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.vitalflow.app.R;

/**
 * What the person sees after asking for a password reset email. Only "no account for this email"
 * looks like success, so the form cannot be used to find out who has an account; every other
 * failure is reported instead of pretending the email was sent.
 */
public enum ResetOutcome {
    SENT(R.string.reset_sent),
    NO_INTERNET(R.string.auth_error_no_internet),
    TOO_MANY_ATTEMPTS(R.string.auth_error_too_many_attempts),
    ACCOUNT_DISABLED(R.string.auth_error_disabled),
    FAILED(R.string.reset_failed);

    @StringRes
    public final int message;

    ResetOutcome(@StringRes int message) {
        this.message = message;
    }

    public static ResetOutcome of(@Nullable Exception e) {
        if (e == null) return SENT;
        if (e instanceof FirebaseNetworkException) return NO_INTERNET;
        if (e instanceof FirebaseTooManyRequestsException) return TOO_MANY_ATTEMPTS;
        if (e instanceof FirebaseAuthInvalidUserException) {
            String code = ((FirebaseAuthInvalidUserException) e).getErrorCode();
            return "ERROR_USER_DISABLED".equals(code) ? ACCOUNT_DISABLED : SENT;
        }
        return FAILED;
    }
}
