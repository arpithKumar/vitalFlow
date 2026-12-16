package com.vitalflow.app.ui.report;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.ui.period.CyclePrediction;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ReportFiguresTest {

    private static DailyHealth day(String date, int water, int steps) {
        return new DailyHealth(date, water, 2000, steps, "0h 0m", 0);
    }

    @Test
    public void averages_onlyOverDaysWithSomethingLogged() {
        List<DailyHealth> days = Arrays.asList(day("2026-12-01", 2000, 0), day("2026-12-02", 0, 0), day("2026-12-03", 1000, 0));
        assertEquals(1500.0, ReportFigures.averageWater(days), 0.01);
        assertNull("steps never synced: not logged, not zero", ReportFigures.averageSteps(days));
    }

    @Test
    public void averages_nothingAtAll() {
        assertNull(ReportFigures.averageWater(Collections.emptyList()));
        assertNull(ReportFigures.averageWater(null));
    }

    @Test
    public void doseCounts_perMedicine_withinTheWindow() {
        long now = 1_000_000_000_000L;
        long day = 86_400_000L;
        List<MedicationHistory> history = Arrays.asList(h("a", "TAKEN", now - day), h("a", "TAKEN", now - 2 * day),
                h("a", "SKIPPED", now - 3 * day), h("a", "TAKEN", now - 40 * day), h("b", "TAKEN", now - day));
        assertArrayEquals(new int[]{2, 1}, ReportFigures.doses(history, "a", now - 30 * day));
        assertArrayEquals(new int[]{0, 0}, ReportFigures.doses(history, "c", now - 30 * day));
    }

    @Test
    public void cycles_areRealCycles_newestFirst_atMostSix() {
        List<PeriodLog> logs = new java.util.ArrayList<>();
        LocalDate start = LocalDate.of(2026, 1, 5);
        for (int c = 0; c < 8; c++) {
            for (int d = 0; d < 4; d++) logs.add(new PeriodLog(start.plusDays(c * 28L + d).toString(), true, 2, d == 0 ? "Cramps" : ""));
        }
        logs.add(new PeriodLog("2026-12-04", false, 0, "None")); // a day with no flow is not a cycle
        List<CyclePrediction.Cycle> cycles = ReportFigures.cycles(logs);
        assertEquals(6, cycles.size());
        assertEquals(start.plusDays(7 * 28L), cycles.get(0).start());
        assertEquals(4, cycles.get(0).durationDays());
        assertEquals(28, cycles.get(0).lengthDays());
    }

    @Test
    public void symptoms_ofOneCycle_noNone() {
        List<PeriodLog> logs = Arrays.asList(new PeriodLog("2026-11-17", true, 2, "Cramps,Headache"),
                new PeriodLog("2026-11-18", true, 2, "Cramps"), new PeriodLog("2026-11-25", false, 0, "None"));
        CyclePrediction.Cycle c = ReportFigures.cycles(logs).get(0);
        assertEquals(Arrays.asList("Cramps", "Headache"), ReportFigures.symptoms(logs, c));
    }

    private static MedicationHistory h(String id, String action, long at) {
        MedicationHistory m = new MedicationHistory(id, id, action);
        m.timestamp = at;
        return m;
    }
}
