package com.vitalflow.app.ui.report;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.ui.period.CyclePrediction;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * How regular the cycle is, for the report: from the lengths between period starts, grouped the
 * same way as on the Cycle screen, so both agree.
 */
public final class CycleRegularity {

    private CycleRegularity() {
    }

    /** The grouping, for the screen (which words it in the phone's language). */
    public enum Level { UNKNOWN, REGULAR, MILD, IRREGULAR }

    public static Level level(@Nullable List<PeriodLog> logs) {
        List<Integer> lengths = lengths(logs);
        if (lengths.isEmpty()) return Level.UNKNOWN;
        int variation = Collections.max(lengths) - Collections.min(lengths);
        return variation <= 7 ? Level.REGULAR : variation <= 10 ? Level.MILD : Level.IRREGULAR;
    }

    /** In English with the figures, for the PDF. */
    static String of(@Nullable List<PeriodLog> logs) {
        List<Integer> lengths = lengths(logs);
        if (lengths.isEmpty()) return "Insufficient Data";
        int variation = Collections.max(lengths) - Collections.min(lengths);
        int average = (int) lengths.stream().mapToInt(Integer::intValue).average().orElse(CyclePrediction.DEFAULT_LENGTH);
        return switch (level(logs)) {
            case REGULAR -> "Regular (Avg " + average + " days)";
            case MILD -> "Mildly Irregular";
            default -> "Irregular (Var " + variation + " days)";
        };
    }

    private static List<Integer> lengths(@Nullable List<PeriodLog> logs) {
        return CyclePrediction.cycles(logs).stream()
                .map(CyclePrediction.Cycle::lengthDays)
                .filter(CyclePrediction::isPlausibleLength)
                .collect(Collectors.toList());
    }
}
