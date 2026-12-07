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
final class CycleRegularity {

    private CycleRegularity() {
    }

    static String of(@Nullable List<PeriodLog> logs) {
        List<Integer> lengths = CyclePrediction.cycles(logs).stream()
                .map(CyclePrediction.Cycle::lengthDays)
                .filter(CyclePrediction::isPlausibleLength)
                .collect(Collectors.toList());
        if (lengths.isEmpty()) return "Insufficient Data";
        int variation = Collections.max(lengths) - Collections.min(lengths);
        int average = (int) lengths.stream().mapToInt(Integer::intValue).average().orElse(CyclePrediction.DEFAULT_LENGTH);
        if (variation <= 7) return "Regular (Avg " + average + " days)";
        if (variation <= 10) return "Mildly Irregular";
        return "Irregular (Var " + variation + " days)";
    }
}
