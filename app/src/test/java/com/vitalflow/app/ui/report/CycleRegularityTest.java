package com.vitalflow.app.ui.report;

import static org.junit.Assert.assertEquals;

import com.vitalflow.app.data.entity.PeriodLog;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class CycleRegularityTest {

    /** A period of {@code days} flow days starting on each date. */
    private static List<PeriodLog> periods(int days, String... starts) {
        List<PeriodLog> logs = new ArrayList<>();
        for (String start : starts) {
            java.time.LocalDate d = java.time.LocalDate.parse(start);
            for (int i = 0; i < days; i++) logs.add(new PeriodLog(d.plusDays(i).toString(), true, 2, "None"));
        }
        Collections.shuffle(logs, new java.util.Random(7));
        return logs;
    }

    @Test
    public void measuredFromPeriodStarts_notBetweenLoggedDays() {
        // Starts 28 days apart, 5-day periods: the old way measured 24-day gaps from each period's end.
        assertEquals(CycleRegularity.Level.REGULAR,
                CycleRegularity.level(periods(5, "2026-08-01", "2026-08-29", "2026-09-26", "2026-10-24")));
    }

    @Test
    public void variation_decidesTheLabel() {
        assertEquals(CycleRegularity.Level.MILD, CycleRegularity.level(periods(3, "2026-06-01", "2026-06-26", "2026-07-30")));
        assertEquals(CycleRegularity.Level.IRREGULAR, CycleRegularity.level(periods(3, "2026-06-01", "2026-06-23", "2026-07-29")));
    }

    @Test
    public void tooFewPeriods_orUnusableGaps() {
        assertEquals(CycleRegularity.Level.UNKNOWN, CycleRegularity.level(periods(5, "2026-08-01")));
        assertEquals(CycleRegularity.Level.UNKNOWN, CycleRegularity.level(new ArrayList<>()));
        assertEquals(CycleRegularity.Level.UNKNOWN, CycleRegularity.level(null));
        // 70 days apart is not a cycle length anyone has; it is ignored, like on the Cycle screen.
        assertEquals(CycleRegularity.Level.UNKNOWN, CycleRegularity.level(periods(5, "2026-06-01", "2026-08-10")));
    }

    @Test
    public void level_matchesTheWording() {
        assertEquals(CycleRegularity.Level.REGULAR, CycleRegularity.level(periods(3, "2026-06-01", "2026-06-29", "2026-07-27")));
        assertEquals(CycleRegularity.Level.MILD, CycleRegularity.level(periods(3, "2026-06-01", "2026-06-26", "2026-07-30")));
        assertEquals(CycleRegularity.Level.IRREGULAR, CycleRegularity.level(periods(3, "2026-06-01", "2026-06-23", "2026-07-29")));
        assertEquals(CycleRegularity.Level.UNKNOWN, CycleRegularity.level(null));
    }
}
