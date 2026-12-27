package com.vitalflow.app.data.account;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What the person uses VitalFlow for (Settings › Focus areas, onboarding). Turning an area off
 * hides it (tab, Home rows, reminders, widgets, voice, report, what the assistant gets); its logs
 * are kept. Water and mood are always on. Nothing chosen yet means everything is on, as before.
 * Saved as the English names below, never labels.
 */
public final class FocusChoice {

    public static final String MEDICINES = "Medicines";
    public static final String CYCLE = "Cycle";
    public static final String HEART = "Heart";
    public static final String WEIGHT = "Weight";
    public static final String SLEEP = "Sleep";
    public static final String STEPS = "Steps";
    public static final String FITNESS = "Fitness";
    /** In the order they are listed everywhere. */
    public static final List<String> AREAS = List.of(MEDICINES, CYCLE, HEART, WEIGHT, SLEEP, STEPS, FITNESS);

    /** Everything on: nothing has been chosen yet. */
    public static final FocusChoice ALL = new FocusChoice(null);

    @Nullable
    private final Set<String> areas;

    private FocusChoice(@Nullable Set<String> areas) {
        this.areas = areas;
    }

    /** @param stored the saved text, or null when nothing has been chosen yet */
    public static FocusChoice parse(@Nullable String stored) {
        if (stored == null) return ALL;
        Set<String> picked = new LinkedHashSet<>();
        for (String part : stored.split(",")) picked.add(part.trim());
        return of(picked);
    }

    /** Ticked from what was already logged (people who used the app before focus areas). */
    public static FocusChoice fromLogs(boolean meds, boolean cycle, boolean heart, boolean weight,
                                       boolean sleep, boolean steps) {
        return fromLogs(meds, cycle, heart, weight, sleep, steps, false);
    }

    public static FocusChoice fromLogs(boolean meds, boolean cycle, boolean heart, boolean weight,
                                       boolean sleep, boolean steps, boolean fitness) {
        boolean[] logged = {meds, cycle, heart, weight, sleep, steps, fitness};
        Set<String> picked = new LinkedHashSet<>();
        for (int i = 0; i < AREAS.size(); i++) if (logged[i]) picked.add(AREAS.get(i));
        return of(picked);
    }

    private static FocusChoice of(Set<String> picked) {
        Set<String> kept = new LinkedHashSet<>();
        for (String area : AREAS) if (picked.contains(area)) kept.add(area); // list order, known names only
        return new FocusChoice(kept);
    }

    /** False until the person has chosen (then everything counts as on). */
    public boolean chosen() {
        return areas != null;
    }

    /**
     * The one-time "New: Fitness" offer: for a choice made before Fitness existed (so it isn't in
     * it), until it has been answered. With nothing chosen everything is on already.
     */
    public boolean offerFitness(boolean answered) {
        return chosen() && !has(FITNESS) && !answered;
    }

    public boolean has(String area) {
        return areas == null || areas.contains(area);
    }

    public FocusChoice with(String area, boolean on) {
        Set<String> next = new LinkedHashSet<>();
        for (String a : AREAS) if (has(a)) next.add(a);
        if (on) next.add(area);
        else next.remove(area);
        return of(next);
    }

    /** The text to save ("Medicines,Sleep"); every area when nothing was chosen. */
    @NonNull
    public String stored() {
        StringBuilder out = new StringBuilder();
        for (String area : AREAS) {
            if (!has(area)) continue;
            if (out.length() > 0) out.append(',');
            out.append(area);
        }
        return out.toString();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof FocusChoice && ((FocusChoice) o).chosen() == chosen()
                && ((FocusChoice) o).stored().equals(stored());
    }

    @Override
    public int hashCode() {
        return stored().hashCode() * 31 + (chosen() ? 1 : 0);
    }
}
