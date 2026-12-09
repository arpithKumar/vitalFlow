package com.vitalflow.app.ui.profile;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.vitalflow.app.R;

/**
 * The AI coach's personality. {@link #stored} is saved in "ai_persona" and read by the AI's tone
 * (AiPolicy matches on the name), so it never changes; the screen shows {@link #label}.
 */
enum CoachPersona {
    STANDARD("Standard Coach", "Standard Coach", R.string.persona_standard, R.string.persona_standard_desc, R.string.persona_standard_example),
    ZEN("Zen Master 🧘‍♀️", "Zen Master", R.string.persona_zen, R.string.persona_zen_desc, R.string.persona_zen_example),
    CHEERLEADER("Cheerleader 📣", "Cheerleader", R.string.persona_cheerleader, R.string.persona_cheerleader_desc, R.string.persona_cheerleader_example),
    DRILL_SERGEANT("Drill Sergeant 🪖", "Drill Sergeant", R.string.persona_drill, R.string.persona_drill_desc, R.string.persona_drill_example);

    final String stored;
    /** What the saved name is recognised by (the emoji may be missing). */
    private final String key;
    @StringRes final int label, description, example;

    CoachPersona(String stored, String key, @StringRes int label, @StringRes int description, @StringRes int example) {
        this.stored = stored;
        this.key = key;
        this.label = label;
        this.description = description;
        this.example = example;
    }

    /** The saved personality; the standard coach when none (or an unknown one) is saved. */
    static CoachPersona of(@Nullable String stored) {
        if (stored != null) {
            for (CoachPersona p : values()) if (stored.contains(p.key)) return p;
        }
        return STANDARD;
    }
}
