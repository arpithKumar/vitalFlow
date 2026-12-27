package com.vitalflow.app.ui.period;

import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The finished cycles of Cycle history: one per cycle, from a period start to the day
 * before the next, oldest first. Gaps that can't be a cycle (a period went unlogged) are left out,
 * like in the average.
 */
final class CycleLengths {

    /** Cycles shown. */
    static final int SHOWN = 6;

    /** One cycle: its first and last day, length, and days of bleeding at its start. */
    record Bar(LocalDate start, LocalDate end, int lengthDays, int periodDays) {
    }

    private CycleLengths() {
    }

    /** @param cycles newest first, as {@link CyclePrediction#cycles} gives them */
    static List<Bar> of(@Nullable List<CyclePrediction.Cycle> cycles) {
        List<Bar> bars = new ArrayList<>();
        if (cycles == null) return bars;
        // Each cycle's length is counted from the previous start, so it belongs to the one before it.
        for (int i = cycles.size() - 1; i >= 1; i--) {
            CyclePrediction.Cycle cycle = cycles.get(i);
            int length = cycles.get(i - 1).lengthDays();
            if (!CyclePrediction.isPlausibleLength(length)) continue;
            bars.add(new Bar(cycle.start(), cycle.start().plusDays(length - 1), length, cycle.durationDays()));
        }
        return bars.size() > SHOWN ? new ArrayList<>(bars.subList(bars.size() - SHOWN, bars.size())) : bars;
    }

    /**
     * The length of the cycle at {@code index} (newest first), from its start to the next start, as
     * the timeline shows it; 0 for the cycle still going.
     */
    static int lengthOf(List<CyclePrediction.Cycle> newestFirst, int index) {
        return index <= 0 ? 0 : newestFirst.get(index - 1).lengthDays();
    }
}
