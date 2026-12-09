package com.vitalflow.app.ui.period;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.PeriodLog;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** What the Log symptoms sheet saves for a day, from the flow and symptoms chosen. */
final class PeriodEntry {

    /** The flow choice; {@link #NOT_CHOSEN} until one is tapped. */
    enum Flow { NOT_CHOSEN, NONE, LIGHT, MEDIUM, HEAVY }

    /** Saved when a log has no symptoms (the format used since the first version). */
    static final String NO_SYMPTOMS = "None";

    private PeriodEntry() {
    }

    /** Save needs a flow choice or at least one symptom. */
    static boolean canSave(Flow flow, Collection<String> symptoms) {
        return flow != Flow.NOT_CHOSEN || !symptoms.isEmpty();
    }

    /**
     * The log for one day, or null when nothing was chosen. Symptoms alone (no flow chosen) are not
     * a period day.
     */
    @Nullable
    static PeriodLog of(String date, Flow flow, List<String> symptoms) {
        if (!canSave(flow, symptoms)) return null;
        int intensity = switch (flow) {
            case LIGHT -> 1;
            case MEDIUM -> 2;
            case HEAVY -> 3;
            default -> 0;
        };
        String stored = symptoms.isEmpty() ? NO_SYMPTOMS : String.join(",", symptoms);
        return new PeriodLog(date, intensity > 0, intensity, stored);
    }

    /** The flow to show when editing a saved day. */
    static Flow flowOf(@Nullable PeriodLog log) {
        if (log == null) return Flow.NOT_CHOSEN;
        if (!log.isFlow) return Flow.NONE;
        if (log.flowIntensity <= 1) return Flow.LIGHT;
        return log.flowIntensity == 2 ? Flow.MEDIUM : Flow.HEAVY;
    }

    /** The saved symptom names of a log ("Cramps,Fatigue"; "None" for none). */
    static List<String> symptomsOf(@Nullable String stored) {
        List<String> list = new ArrayList<>();
        if (stored == null || stored.isEmpty() || stored.equalsIgnoreCase(NO_SYMPTOMS)) return list;
        for (String s : stored.split(",")) {
            if (!s.trim().isEmpty()) list.add(s.trim());
        }
        return list;
    }
}
