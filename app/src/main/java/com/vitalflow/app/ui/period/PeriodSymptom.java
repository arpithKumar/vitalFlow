package com.vitalflow.app.ui.period;

import android.content.Context;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.vitalflow.app.R;

/**
 * The symptoms of the Log symptoms sheet. {@link #stored} is what is saved in a log (the English
 * names used since the first version); it never changes, so old logs and translations keep matching.
 * The screen shows {@link #label}.
 */
public enum PeriodSymptom {
    CRAMPS("Cramps", R.string.symptom_cramps, Group.BODY),
    HEADACHE("Headache", R.string.symptom_headache, Group.BODY),
    BACK_PAIN("Back Pain", R.string.symptom_back_pain, Group.BODY),
    BREAST_PAIN("Breast Pain", R.string.symptom_breast_pain, Group.BODY),
    PELVIC_PAIN("Pelvic Pain", R.string.symptom_pelvic_pain, Group.BODY),
    FATIGUE("Fatigue", R.string.symptom_fatigue, Group.BODY),
    MOOD_SWINGS("Mood Swings", R.string.symptom_mood_swings, Group.MOOD),
    ANXIETY("Anxiety", R.string.symptom_anxiety, Group.MOOD),
    INSOMNIA("Insomnia", R.string.symptom_insomnia, Group.MOOD),
    BRAIN_FOG("Brain Fog", R.string.symptom_brain_fog, Group.MOOD),
    CRAVINGS("Cravings", R.string.symptom_cravings, Group.MOOD),
    BLOATING("Bloating", R.string.symptom_bloating, Group.DIGESTION),
    NAUSEA("Nausea", R.string.symptom_nausea, Group.DIGESTION),
    CONSTIPATION("Constipation", R.string.symptom_constipation, Group.DIGESTION),
    DIARRHOEA("Diarrhea", R.string.symptom_diarrhoea, Group.DIGESTION),
    ACNE("Acne", R.string.symptom_acne, Group.SKIN),
    OILY_SKIN("Oily Skin", R.string.symptom_oily_skin, Group.SKIN),
    EXTRA_HAIR("Excess Hair Growth", R.string.symptom_extra_hair, Group.SKIN),
    HAIR_LOSS("Hair Loss", R.string.symptom_hair_loss, Group.SKIN),
    WEIGHT_GAIN("Rapid Weight Gain", R.string.symptom_weight_gain, Group.SKIN),
    SPOTTING("Spotting", R.string.symptom_spotting, Group.SKIN);

    /** The sheet's four groups, in order. */
    enum Group {
        BODY(R.string.symptom_group_body),
        MOOD(R.string.symptom_group_mood),
        DIGESTION(R.string.symptom_group_digestion),
        SKIN(R.string.symptom_group_skin);

        @StringRes final int label;

        Group(@StringRes int label) {
            this.label = label;
        }
    }

    final String stored;
    @StringRes final int label;
    final Group group;

    PeriodSymptom(String stored, @StringRes int label, Group group) {
        this.stored = stored;
        this.label = label;
        this.group = group;
    }

    /** The symptom saved under this name, or null for a name this version doesn't know. */
    @Nullable
    static PeriodSymptom of(@Nullable String stored) {
        if (stored == null) return null;
        String name = stored.trim();
        for (PeriodSymptom s : values()) {
            if (s.stored.equalsIgnoreCase(name)) return s;
        }
        return null;
    }

    /** What to show for a saved name; an unknown name is shown as saved. */
    public static String label(Context context, String stored) {
        PeriodSymptom s = of(stored);
        return s != null ? context.getString(s.label) : stored.trim();
    }
}
