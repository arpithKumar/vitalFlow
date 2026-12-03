package com.vitalflow.app.ai.safety;

import androidx.annotation.Nullable;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * The remote off switch, as read from Firebase Remote Config (docs/AI_SAFETY.md §6). The owner can
 * turn all AI off, or single features, on every installed app without an update, for example if a
 * model starts giving harmful answers. Until a value is fetched, everything is on.
 */
public final class AiSwitches {

    public static final String DEFAULT_FALLBACK_MODEL = "gemini-3.5-flash-lite";
    public static final AiSwitches DEFAULTS = new AiSwitches(true, null, null);

    private final boolean aiEnabled;
    private final Set<String> offFeatures = new HashSet<>();
    /** Used once when the chosen model is missing or overloaded. */
    public final String fallbackModel;

    public AiSwitches(boolean aiEnabled, @Nullable String offFeatures, @Nullable String fallbackModel) {
        this.aiEnabled = aiEnabled;
        if (offFeatures != null) {
            for (String f : offFeatures.split(",")) {
                String key = f.trim().toLowerCase(Locale.ROOT);
                if (!key.isEmpty()) this.offFeatures.add(key);
            }
        }
        this.fallbackModel = fallbackModel == null || fallbackModel.trim().isEmpty()
                ? DEFAULT_FALLBACK_MODEL : fallbackModel.trim();
    }

    public boolean isOff(AiTask task) {
        return !aiEnabled || offFeatures.contains(task.key);
    }
}
