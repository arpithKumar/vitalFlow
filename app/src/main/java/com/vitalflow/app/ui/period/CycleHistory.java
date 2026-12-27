package com.vitalflow.app.ui.period;

import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Cycle history (docs/design/lumen-v5-steps-sleep-cycle.html): the finished cycles, the one going
 * on now, the person's usual range and average. Shown from two finished cycles; the trend view
 * from three.
 */
final class CycleHistory {

    static final int NEEDED = 2;
    static final int NEEDED_FOR_TREND = 3;
    /** A cycle this many days past either end of the usual range is marked. */
    private static final int MARGIN_DAYS = 2;

    /** The cycle going on: its first day, today's day number and the days of bleeding logged. */
    record Current(LocalDate start, int day, int periodDays) {
    }

    private final List<CycleLengths.Bar> finished;
    @Nullable private final Current current;
    private final int average, usualLow, usualHigh;

    private CycleHistory(List<CycleLengths.Bar> finished, @Nullable Current current) {
        this.finished = finished;
        this.current = current;
        List<Integer> lengths = new ArrayList<>();
        long total = 0;
        for (CycleLengths.Bar b : finished) {
            lengths.add(b.lengthDays());
            total += b.lengthDays();
        }
        average = lengths.isEmpty() ? 0 : Math.round((float) total / lengths.size());
        Collections.sort(lengths);
        // With four or more, one unusual cycle at either end doesn't stretch the range.
        if (lengths.size() >= 4) lengths = lengths.subList(1, lengths.size() - 1);
        usualLow = lengths.isEmpty() ? 0 : lengths.get(0);
        usualHigh = lengths.isEmpty() ? 0 : lengths.get(lengths.size() - 1);
    }

    /** @param cycles newest first, as {@link CyclePrediction#cycles} gives them */
    static CycleHistory of(@Nullable List<CyclePrediction.Cycle> cycles, LocalDate today) {
        Current current = null;
        if (cycles != null && !cycles.isEmpty() && !cycles.get(0).start().isAfter(today)) {
            CyclePrediction.Cycle c = cycles.get(0);
            current = new Current(c.start(), (int) ChronoUnit.DAYS.between(c.start(), today) + 1, c.durationDays());
        }
        return new CycleHistory(CycleLengths.of(cycles), current);
    }

    boolean enough() {
        return finished.size() >= NEEDED;
    }

    boolean trendReady() {
        return finished.size() >= NEEDED_FOR_TREND;
    }

    /** Finished cycles towards the {@link #NEEDED} two, for the "1 of 2" dots. */
    int progress() {
        return Math.min(NEEDED, finished.size());
    }

    /** Finished cycles, oldest first. */
    List<CycleLengths.Bar> finished() {
        return finished;
    }

    List<CycleLengths.Bar> newestFirst() {
        List<CycleLengths.Bar> rows = new ArrayList<>(finished);
        Collections.reverse(rows);
        return rows;
    }

    @Nullable
    Current current() {
        return current;
    }

    int average() {
        return average;
    }

    int usualLow() {
        return usualLow;
    }

    int usualHigh() {
        return usualHigh;
    }

    /** Whether a cycle's length is clearly outside the person's usual range. */
    boolean differs(int lengthDays) {
        return enough() && (lengthDays > usualHigh + MARGIN_DAYS || lengthDays < usualLow - MARGIN_DAYS);
    }
}
