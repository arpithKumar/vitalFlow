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

    /**
     * Answered on onboarding, before the first sign-in. That sign-in erases leftovers whose owner is
     * unknown, but these were just chosen by the person signing in, so they stay (still erased on log
     * out or when another account signs in).
     */
    private static final Set<String> ONBOARDING_KEYS = Set.of(
            "onboard_name", "daily_water_goal_ml", "sleep_goal_hours");

    /** What the first sign-in on this phone erases: as on log out, but keeping the onboarding answers. */
    public static Set<String> keysToRemoveBeforeFirstSignIn(Set<String> stored) {
        Set<String> remove = keysToRemove(stored);
        remove.removeAll(ONBOARDING_KEYS);
        return remove;
    }

    public static Set<String> keysToRemove(Set<String> stored) {
        Set<String> remove = new HashSet<>(stored);
        remove.removeAll(PHONE_KEYS);
        return remove;
    }
}
