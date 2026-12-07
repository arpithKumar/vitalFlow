package com.vitalflow.app.ai.safety;


import com.google.firebase.remoteconfig.FirebaseRemoteConfig;
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.BuildConfig;

import java.util.HashMap;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Reads the remote AI settings from Firebase Remote Config (docs/AI_SAFETY.md §6):
 *
 * <ul>
 *   <li>{@code ai_enabled} (boolean): false turns every AI feature off;</li>
 *   <li>{@code ai_off_features} (text): feature names to turn off, separated by commas, for example
 *       {@code chat,voice_log} (names in {@link AiTask#key});</li>
 *   <li>{@code ai_fallback_model} (text): model used once when the chosen one is missing or busy;</li>
 *   <li>{@code emergency_contacts} (JSON text): numbers that add to or correct the built-in list
 *       (see {@link EmergencyContacts#forCountry(String, String)}).</li>
 * </ul>
 *
 * <p>Values are fetched at start and kept on the phone, so the last fetched values apply offline.
 * Until anything is fetched, the defaults leave every feature on.
 */
@Singleton
public class AiRemoteConfig {

    static final String AI_ENABLED = "ai_enabled";
    static final String AI_OFF_FEATURES = "ai_off_features";
    static final String AI_FALLBACK_MODEL = "ai_fallback_model";
    static final String EMERGENCY_CONTACTS = "emergency_contacts";

    @Inject
    public AiRemoteConfig() {
    }

    /** Sets the defaults and fetches new values in the background. */
    public void refresh() {
        try {
            FirebaseRemoteConfig config = FirebaseRemoteConfig.getInstance();
            config.setConfigSettingsAsync(new FirebaseRemoteConfigSettings.Builder()
                    .setMinimumFetchIntervalInSeconds(BuildConfig.DEBUG ? 0 : 3600)
                    .build());
            Map<String, Object> defaults = new HashMap<>();
            defaults.put(AI_ENABLED, true);
            defaults.put(AI_OFF_FEATURES, "");
            defaults.put(AI_FALLBACK_MODEL, AiSwitches.DEFAULT_FALLBACK_MODEL);
            defaults.put(EMERGENCY_CONTACTS, "");
            config.setDefaultsAsync(defaults);
            config.fetchAndActivate().addOnFailureListener(e -> {
                AppLog.warn("AiRemoteConfig", "Fetch failed; using the last values", e);
            });
        } catch (RuntimeException e) {
            AppLog.error("AiRemoteConfig", "Remote Config unavailable", e);
        }
    }

    public AiSwitches switches() {
        try {
            FirebaseRemoteConfig config = FirebaseRemoteConfig.getInstance();
            return new AiSwitches(config.getBoolean(AI_ENABLED), config.getString(AI_OFF_FEATURES),
                    config.getString(AI_FALLBACK_MODEL));
        } catch (RuntimeException e) {
            return AiSwitches.DEFAULTS;
        }
    }

    /** The remote numbers list, or an empty string. */
    public String emergencyContactsJson() {
        try {
            return FirebaseRemoteConfig.getInstance().getString(EMERGENCY_CONTACTS);
        } catch (RuntimeException e) {
            return "";
        }
    }
}
