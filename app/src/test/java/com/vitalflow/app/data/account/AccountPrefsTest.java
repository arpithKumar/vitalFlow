package com.vitalflow.app.data.account;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Set;

/** Which saved settings belong to the account (erased on log out) and which to the phone (kept). */
public class AccountPrefsTest {

    @Test
    public void keysToRemove_accountSettings_removed_deviceSettings_kept() {
        Set<String> stored = Set.of(
                "streak_count", "daily_water_goal_ml", "onboard_name", "ai_persona", "is_pro_member",
                "last_sync_timestamp", "biometric_enabled", "user_gemini_model",
                "hc_vitals_changed_after",
                "IS_FIRST_RUN", "is_first_time_menu_hint_shown", "hc_perms_asked", "hc_perms_asked_for");

        assertEquals(Set.of(
                        "streak_count", "daily_water_goal_ml", "onboard_name", "ai_persona", "is_pro_member",
                        "last_sync_timestamp", "biometric_enabled", "user_gemini_model", "hc_vitals_changed_after"),
                AccountPrefs.keysToRemove(stored));
    }

    @Test
    public void keysToRemove_unknownKey_removed() {
        // A setting added later is treated as the account's unless it is listed as the phone's.
        assertEquals(Set.of("some_new_setting"), AccountPrefs.keysToRemove(Set.of("some_new_setting")));
    }

    @Test
    public void firstSignIn_keepsOnboardingAnswers_butErasesTheRest() {
        // Onboarding is answered before the first sign-in; that sign-in erases leftovers of unknown
        // owner, but the name and goals just chosen belong to the person signing in.
        Set<String> stored = Set.of("onboard_name", "daily_water_goal_ml", "sleep_goal_hours",
                "streak_count", "IS_FIRST_RUN");
        assertEquals(Set.of("streak_count"), AccountPrefs.keysToRemoveBeforeFirstSignIn(stored));
    }

    @Test
    public void logOut_stillErasesOnboardingAnswers() {
        assertEquals(Set.of("onboard_name", "daily_water_goal_ml", "sleep_goal_hours"),
                AccountPrefs.keysToRemove(Set.of("onboard_name", "daily_water_goal_ml", "sleep_goal_hours")));
    }
}
