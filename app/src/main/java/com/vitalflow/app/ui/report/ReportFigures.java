package com.vitalflow.app.ui.report;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.ui.period.CyclePrediction;
import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;

/** Figures for the health report (PDF), worked out only from what was logged. */
public final class ReportFigures {

    /** Cycles shown in the report's table. */
    public static final int CYCLES_SHOWN = 6;

    private ReportFigures() {
    }

    /** Average water on the days some was logged, or null when none was. */
    @Nullable
    public static Double averageWater(@Nullable List<DailyHealth> days) {
        return averageOfLogged(days, DailyHealth::getWaterIntakeMl);
    }

    /** Average steps on the days steps came in, or null (Health Connect off, say) rather than 0. */
    @Nullable
    public static Double averageSteps(@Nullable List<DailyHealth> days) {
        return averageOfLogged(days, DailyHealth::getStepCount);
    }

    @Nullable
    private static Double averageOfLogged(@Nullable List<DailyHealth> days, ToIntFunction<DailyHealth> value) {
        if (days == null) return null;
        long sum = 0;
        int n = 0;
        for (DailyHealth d : days) {
            int v = value.applyAsInt(d);
            if (v > 0) {
                sum += v;
                n++;
            }
        }
        return n == 0 ? null : (double) sum / n;
    }

    /** {taken, skipped} for one medicine since {@code since} (epoch ms). */
    public static int[] doses(@Nullable List<MedicationHistory> history, String medId, long since) {
        int[] counts = new int[2];
        if (history == null) return counts;
        for (MedicationHistory h : history) {
            if (h.timestamp < since || !medId.equals(h.medId) || h.action == null) continue;
            if ("TAKEN".equals(h.action)) counts[0]++;
            else if ("SKIPPED".equals(h.action)) counts[1]++;
        }
        return counts;
    }

    /** The latest cycles (newest first), as the Cycle screen finds them; days with no flow are not cycles. */
    public static List<CyclePrediction.Cycle> cycles(@Nullable List<PeriodLog> logs) {
        List<CyclePrediction.Cycle> all = CyclePrediction.cycles(logs);
        return new ArrayList<>(all.subList(0, Math.min(CYCLES_SHOWN, all.size())));
    }

    /** Symptoms logged during one period (stored names, in the order first logged; "None" left out). */
    public static List<String> symptoms(@Nullable List<PeriodLog> logs, CyclePrediction.Cycle cycle) {
        Set<String> names = new LinkedHashSet<>();
        if (logs == null) return new ArrayList<>();
        List<PeriodLog> sorted = new ArrayList<>(logs);
        sorted.sort((a, b) -> String.valueOf(a.date).compareTo(String.valueOf(b.date)));
        for (PeriodLog log : sorted) {
            LocalDate day = DateKeys.parseDay(log.date);
            if (day == null || day.isBefore(cycle.start()) || day.isAfter(cycle.end()) || log.symptoms == null) continue;
            for (String s : log.symptoms.split(",")) {
                String name = s.trim();
                if (!name.isEmpty() && !name.equalsIgnoreCase("None")) names.add(name);
            }
        }
        return new ArrayList<>(names);
    }
}
