package com.vitalflow.app.auth;

import androidx.annotation.Nullable;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserInfo;
import com.vitalflow.app.BuildConfig;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Email-and-password accounts must confirm their email before using the app. Google accounts arrive
 * verified. Debug builds may exempt test accounts (BuildConfig.VERIFICATION_EXEMPT_EMAILS, empty in
 * release builds).
 */
public final class EmailVerification {

    private EmailVerification() {
    }

    /** Whether this signed-in user must still confirm their email. */
    public static boolean isRequired(FirebaseUser user) {
        boolean usesPassword = false;
        for (UserInfo info : user.getProviderData()) {
            if ("password".equals(info.getProviderId())) usesPassword = true;
        }
        return isRequired(usesPassword, user.isEmailVerified(), user.getEmail(),
                parseExempt(BuildConfig.VERIFICATION_EXEMPT_EMAILS));
    }

    static boolean isRequired(boolean usesPassword, boolean verified, @Nullable String email, Set<String> exempt) {
        if (!usesPassword || verified) return false;
        return email == null || !exempt.contains(email.trim().toLowerCase(Locale.ROOT));
    }

    static Set<String> parseExempt(@Nullable String list) {
        Set<String> emails = new HashSet<>();
        if (list == null) return emails;
        for (String part : list.split(",")) {
            String email = part.trim().toLowerCase(Locale.ROOT);
            if (!email.isEmpty()) emails.add(email);
        }
        return emails;
    }
}
