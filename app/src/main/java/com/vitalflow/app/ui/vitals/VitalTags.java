package com.vitalflow.app.ui.vitals;

import android.content.Context;

import androidx.annotation.Nullable;

import com.vitalflow.app.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Context and symptom tags are saved as fixed English words ("Missed Meds"); this shows them in
 * the phone's language. Other tags (e.g. a Health Connect source) are shown as saved.
 */
final class VitalTags {

    private static final Map<String, Integer> LABELS = Map.ofEntries(
            Map.entry("Post-Workout", R.string.vitals_ctx_post_workout),
            Map.entry("Missed Meds", R.string.vitals_ctx_missed_meds),
            Map.entry("Stressed", R.string.vitals_ctx_stressed),
            Map.entry("Resting", R.string.vitals_ctx_resting),
            Map.entry("Just Woke Up", R.string.vitals_ctx_woke_up),
            Map.entry("After A Meal", R.string.vitals_ctx_after_meal),
            Map.entry("After Caffeine", R.string.vitals_ctx_caffeine),
            Map.entry("Poor Sleep", R.string.vitals_ctx_poor_sleep),
            Map.entry("Feeling Unwell", R.string.vitals_ctx_unwell),
            Map.entry("Dizziness", R.string.vitals_sym_dizziness),
            Map.entry("Nausea", R.string.vitals_sym_nausea),
            Map.entry("Headache", R.string.vitals_sym_headache),
            Map.entry("Fatigue", R.string.vitals_sym_fatigue),
            Map.entry("Palpitations", R.string.vitals_sym_palpitations),
            Map.entry("Short Of Breath", R.string.vitals_sym_breath),
            Map.entry("Chest Discomfort", R.string.vitals_sym_chest),
            Map.entry("Blurred Vision", R.string.vitals_sym_vision));

    private VitalTags() {
    }

    /** Context then symptoms, each tag labelled, joined with " · "; empty when there are none. */
    static String label(Context context, @Nullable String contextTags, @Nullable String symptoms) {
        List<String> out = new ArrayList<>();
        for (String list : new String[]{contextTags, symptoms}) {
            if (list == null) continue;
            for (String tag : list.split(",")) {
                String t = tag.trim();
                if (t.isEmpty()) continue;
                Integer res = LABELS.get(t);
                out.add(res != null ? context.getString(res) : t);
            }
        }
        return String.join(" · ", out);
    }
}
