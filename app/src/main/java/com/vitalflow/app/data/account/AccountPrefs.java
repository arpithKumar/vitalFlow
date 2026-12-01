package com.vitalflow.app.data.account;

import java.util.HashSet;
import java.util.Set;

/**
 * Settings in {@code vital_prefs} belong to the signed-in account unless listed here as the phone's.
 * Unknown keys count as the account's, so a setting added later is erased on log out by default.
 */
public final class AccountPrefs {

    static final String FILE = "vital_prefs";

    /** Kept across accounts: about the phone and the app, not about the person. */
    private static final Set<String> PHONE_KEYS = Set.of(
            "IS_FIRST_RUN",                     // onboarding done
            "is_first_time_menu_hint_shown",    // one-time hint
            "hc_perms_asked",                   // Health Connect permissions are per app, not per account
            "hc_perms_asked_for");              // (the older yes/no and the newer list of what was asked)

    private AccountPrefs() {
    }

    public static Set<String> keysToRemove(Set<String> stored) {
        Set<String> remove = new HashSet<>(stored);
        remove.removeAll(PHONE_KEYS);
        return remove;
    }
}
