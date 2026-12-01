package com.vitalflow.app.auth;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What the login screen accepts before asking Firebase. Emails are trimmed; passwords are taken exactly
 * as typed. New passwords follow current guidance (NIST SP 800-63B): a minimum length and no
 * well-known passwords, rather than rules about character kinds.
 */
public final class CredentialRules {

    public static final int MIN_PASSWORD_LENGTH = 8;

    public enum PasswordProblem { NONE, TOO_SHORT, TOO_COMMON }

    // One "@", a non-empty local part and a domain with a dot; no spaces. Firebase does the real check.
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+$");

    /** Lower-cased. Short on purpose: it catches the passwords tried first, not every weak one. */
    private static final Set<String> COMMON = Set.of(
            "password", "password1", "password12", "password123", "passw0rd", "p@ssw0rd", "p@ssword",
            "12345678", "123456789", "1234567890", "87654321", "11111111", "00000000", "12341234",
            "qwerty123", "qwertyuiop", "1q2w3e4r", "1qaz2wsx", "asdfghjk", "zxcvbnm1", "abc12345",
            "abcd1234", "iloveyou", "iloveyou1", "sunshine", "princess", "football", "baseball",
            "welcome1", "welcome123", "letmein1", "trustno1", "superman", "starwars", "whatever",
            "dragon123", "monkey123", "admin123", "changeme", "computer", "internet", "michelle",
            "jennifer", "1password", "vitalflow", "vitalflow1", "vitalflow123", "health123");

    private CredentialRules() {
    }

    public static boolean isValidEmail(String email) {
        return email != null && EMAIL.matcher(email.trim()).matches();
    }

    public static boolean isLongEnough(String password) {
        return password != null && password.length() >= MIN_PASSWORD_LENGTH;
    }

    public static boolean isCommon(String password) {
        return password != null && COMMON.contains(password.toLowerCase(Locale.ROOT));
    }

    /** For a new password (sign-up): the first rule it fails, or NONE. */
    public static PasswordProblem newPasswordProblem(String password) {
        if (!isLongEnough(password)) return PasswordProblem.TOO_SHORT;
        if (isCommon(password)) return PasswordProblem.TOO_COMMON;
        return PasswordProblem.NONE;
    }
}
