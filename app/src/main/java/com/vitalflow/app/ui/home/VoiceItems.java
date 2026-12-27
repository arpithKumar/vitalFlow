package com.vitalflow.app.ui.home;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.repository.GeminiRepository.VoiceAction;
import com.vitalflow.app.ui.vitals.VitalInput;
import com.vitalflow.app.ui.vitals.VitalType;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * What the AI heard, sorted: the things to log (each checked as if typed; anything outside the
 * bounds is dropped) and a question, which goes to the chat in the person's own words.
 */
final class VoiceItems {

    final List<VoiceAction> toLog = new ArrayList<>();
    /** Focus areas (stored names) that were heard but are turned off, so not logged. */
    final List<String> turnedOff = new ArrayList<>();
    @Nullable final String question;

    private VoiceItems(@Nullable String question) {
        this.question = question;
    }

    static VoiceItems of(@Nullable List<VoiceAction> heard, String spoken) {
        return of(heard, spoken, com.vitalflow.app.data.account.FocusChoice.ALL);
    }

    /** A period start needs Cycle and "took my medicines" Medicines (Settings › Focus areas). */
    static VoiceItems of(@Nullable List<VoiceAction> heard, String spoken, com.vitalflow.app.data.account.FocusChoice focus) {
        List<String> off = new ArrayList<>();
        boolean asked = false;
        List<VoiceAction> logs = new ArrayList<>();
        if (heard != null) {
            for (VoiceAction a : heard) {
                if (a == null || a.action == null) continue;
                switch (a.action) {
                    case "QUESTION" -> asked = true;
                    case "MOOD" -> {
                        if (a.mood >= 1 && a.mood <= 5) logs.add(a);
                    }
                    case "VITAL" -> {
                        if (checkReading(a)) logs.add(a);
                    }
                    case "PERIOD" -> {
                        if (focus.has(com.vitalflow.app.data.account.FocusChoice.CYCLE)) logs.add(a);
                        else if (!off.contains(com.vitalflow.app.data.account.FocusChoice.CYCLE)) off.add(com.vitalflow.app.data.account.FocusChoice.CYCLE);
                    }
                    case "MEDICATION" -> {
                        if (focus.has(com.vitalflow.app.data.account.FocusChoice.MEDICINES)) logs.add(a);
                        else if (!off.contains(com.vitalflow.app.data.account.FocusChoice.MEDICINES)) off.add(com.vitalflow.app.data.account.FocusChoice.MEDICINES);
                    }
                    default -> logs.add(a);
                }
            }
        }
        String question = asked ? (spoken.trim().isEmpty() ? null : spoken.trim()) : null;
        VoiceItems items = new VoiceItems(question);
        items.toLog.addAll(logs);
        items.turnedOff.addAll(off);
        return items;
    }

    /** The reading's type, or null for one the app doesn't keep. */
    @Nullable
    static VitalType type(VoiceAction a) {
        if (a.vital_type == null) return null;
        try {
            return VitalType.valueOf(a.vital_type);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean checkReading(VoiceAction a) {
        VitalType t = type(a);
        if (t == null) return false;
        VitalInput.Result r = VitalInput.check(t, plain(a.value1),
                t == VitalType.BLOOD_PRESSURE ? plain(a.value2) : null);
        if (r.error() != VitalInput.Error.NONE) return false;
        a.reading1 = r.value1();
        a.reading2 = r.value2();
        return true;
    }

    private static String plain(double v) {
        return v == 0 ? "" : BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
    }
}
