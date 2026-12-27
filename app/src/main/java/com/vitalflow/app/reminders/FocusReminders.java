package com.vitalflow.app.reminders;

import com.vitalflow.app.data.account.FocusChoice;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Which reminders your focus areas allow (Settings › Focus areas). An area turned off stops its
 * reminders; family members' medicine reminders follow their own "Track for…" choices instead.
 */
public final class FocusReminders {

    private FocusReminders() {
    }

    public static boolean allowed(HealthReminders.Slot slot, FocusChoice focus) {
        return switch (slot) {
            case CYCLE -> focus.has(FocusChoice.CYCLE);
            case DOSES -> focus.has(FocusChoice.MEDICINES);
            case READINGS -> focus.has(FocusChoice.HEART) || focus.has(FocusChoice.WEIGHT);
            case SLEEP -> focus.has(FocusChoice.SLEEP);
        };
    }

    /** The reading types to check in on: weight with Weight, the rest with Heart & BP. */
    public static Set<String> readingTypes(Set<String> chosen, FocusChoice focus) {
        Set<String> kept = new LinkedHashSet<>();
        for (String type : chosen) {
            boolean weight = "Weight".equals(type);
            if (weight ? focus.has(FocusChoice.WEIGHT) : focus.has(FocusChoice.HEART)) kept.add(type);
        }
        return kept;
    }

    /** @param personId whose medicine it is ('' = yours) */
    public static boolean doseRemindersOn(FocusChoice focus, String personId) {
        return (personId != null && !personId.isEmpty()) || focus.has(FocusChoice.MEDICINES);
    }
}
