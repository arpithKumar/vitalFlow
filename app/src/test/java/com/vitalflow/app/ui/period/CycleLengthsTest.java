package com.vitalflow.app.ui.period;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.PeriodLog;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The Cycle length chart: one bar per finished cycle, from one period start to the next. */
public class CycleLengthsTest {

    /** {@code days} flow days from each start. */
    private static List<PeriodLog> periods(int days, String... starts) {
        List<PeriodLog> logs = new ArrayList<>();
        for (String s : starts) {
            LocalDate start = LocalDate.parse(s);
            for (int i = 0; i < days; i++) logs.add(new PeriodLog(start.plusDays(i).toString(), true, 2, ""));
        }
        return logs;
    }

    @Test
    public void eachBarRunsFromOneStartToTheNext_oldestFirst() {
        List<CycleLengths.Bar> bars = CycleLengths.of(CyclePrediction.cycles(
                periods(5, "2026-08-01", "2026-08-29", "2026-09-30")));
        assertEquals(2, bars.size());
        assertEquals(LocalDate.parse("2026-08-01"), bars.get(0).start());
        assertEquals(LocalDate.parse("2026-08-28"), bars.get(0).end());
        assertEquals(28, bars.get(0).lengthDays());
        assertEquals("days of bleeding in that cycle", 5, bars.get(0).periodDays());
        assertEquals(32, bars.get(1).lengthDays());
    }

    @Test
    public void keepsTheLatestSix() {
        List<CycleLengths.Bar> bars = CycleLengths.of(CyclePrediction.cycles(periods(4,
                "2026-01-01", "2026-01-29", "2026-02-26", "2026-03-26", "2026-04-23", "2026-05-21",
                "2026-06-18", "2026-07-16", "2026-08-13")));
        assertEquals(6, bars.size());
        // 9 starts make 8 cycles; the latest six begin on Feb 26.
        assertEquals(LocalDate.parse("2026-02-26"), bars.get(0).start());
    }

    @Test
    public void leavesOutGapsThatArentACycle() {
        // A gap of 120 days is a missed log, not a cycle.
        List<CycleLengths.Bar> bars = CycleLengths.of(CyclePrediction.cycles(
                periods(5, "2026-01-01", "2026-05-01", "2026-05-29")));
        assertEquals(1, bars.size());
        assertEquals(28, bars.get(0).lengthDays());
    }

    @Test
    public void oneOrNoPeriodHasNoBars() {
        assertTrue(CycleLengths.of(CyclePrediction.cycles(periods(5, "2026-08-01"))).isEmpty());
        assertTrue(CycleLengths.of(Collections.emptyList()).isEmpty());
    }

    @Test
    public void usualRange() {
        assertTrue(CycleLengths.isUsual(21));
        assertTrue(CycleLengths.isUsual(35));
        assertTrue(!CycleLengths.isUsual(20) && !CycleLengths.isUsual(36));
    }
}
