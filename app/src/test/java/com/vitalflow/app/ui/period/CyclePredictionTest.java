package com.vitalflow.app.ui.period;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.PeriodLog;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

/** Cycle maths on calendar dates (carries over the cases of the old CycleHelperTest). */
public class CyclePredictionTest {

    private static List<PeriodLog> flowDays(String... dates) {
        List<PeriodLog> logs = new ArrayList<>();
        for (String d : dates) logs.add(new PeriodLog(d, true, 2, ""));
        return logs;
    }

    private static LocalDate d(String iso) {
        return LocalDate.parse(iso);
    }

    // --- Cycles ---

    @Test
    public void noLogs_noCycles() {
        assertEquals(0, CyclePrediction.cycles(Collections.emptyList()).size());
    }

    @Test
    public void consecutiveFlowDays_formOneCycle() {
        List<CyclePrediction.Cycle> c = CyclePrediction.cycles(
                flowDays("2026-01-12", "2026-01-13", "2026-01-14", "2026-01-15", "2026-01-16"));
        assertEquals(1, c.size());
        assertEquals(d("2026-01-12"), c.get(0).start());
        assertEquals(d("2026-01-16"), c.get(0).end());
        assertEquals(5, c.get(0).durationDays());
        assertEquals("the first cycle has no previous period to measure against", 0, c.get(0).lengthDays());
    }

    @Test
    public void gapOverTenDays_startsANewCycle_newestFirst() {
        List<CyclePrediction.Cycle> c = CyclePrediction.cycles(
                flowDays("2026-01-01", "2026-01-02", "2026-01-29", "2026-01-30", "2026-01-31"));
        assertEquals(2, c.size());
        assertEquals(d("2026-01-29"), c.get(0).start());
        assertEquals(3, c.get(0).durationDays());
        assertEquals("start to start, Jan 1 -> Jan 29", 28, c.get(0).lengthDays());
        assertEquals(d("2026-01-01"), c.get(1).start());
    }

    @Test
    public void gapOfExactlyTenDays_staysOneCycle_elevenStartsANewOne() {
        assertEquals(1, CyclePrediction.cycles(flowDays("2026-01-01", "2026-01-11")).size());
        assertEquals(11, CyclePrediction.cycles(flowDays("2026-01-01", "2026-01-11")).get(0).durationDays());
        assertEquals(2, CyclePrediction.cycles(flowDays("2026-01-01", "2026-01-12")).size());
    }

    @Test
    public void daysWithoutFlow_unsortedInput_andBadDates_areHandled() {
        List<PeriodLog> logs = new ArrayList<>();
        logs.add(new PeriodLog("2026-01-05", false, 0, "Cramps"));
        logs.add(new PeriodLog("not-a-date", true, 2, ""));
        logs.add(new PeriodLog("2026-01-06", true, 2, ""));
        logs.add(new PeriodLog("2026-01-20", false, 0, "Headache"));
        List<CyclePrediction.Cycle> c = CyclePrediction.cycles(logs);
        assertEquals(1, c.size());
        assertEquals(1, c.get(0).durationDays());

        assertEquals(CyclePrediction.cycles(flowDays("2026-01-01", "2026-01-02", "2026-01-29")).get(0).start(),
                CyclePrediction.cycles(flowDays("2026-01-29", "2026-01-02", "2026-01-01")).get(0).start());
    }

    // --- Average length ---

    private static CyclePrediction.Cycle cycleOfLength(int length) {
        return new CyclePrediction.Cycle(d("2026-01-01"), d("2026-01-05"), 5, length);
    }

    @Test
    public void averageLength() {
        assertEquals(28, CyclePrediction.averageLength(Collections.emptyList()));
        assertEquals(28, CyclePrediction.averageLength(Collections.singletonList(cycleOfLength(31))));
        assertEquals("outliers (0, 10, 60) are ignored", 29, CyclePrediction.averageLength(Arrays.asList(
                cycleOfLength(0), cycleOfLength(28), cycleOfLength(30), cycleOfLength(10), cycleOfLength(60))));
        assertEquals(28, CyclePrediction.averageLength(Arrays.asList(cycleOfLength(0), cycleOfLength(10), cycleOfLength(60))));
        assertEquals("truncated, not rounded", 28, CyclePrediction.averageLength(Arrays.asList(cycleOfLength(28), cycleOfLength(29))));
    }

    // --- Prediction ---

    @Test
    public void prediction_fromTheLastStartAndAverage() {
        // Cycles start Oct 4 and Nov 1 (28 days); next ~Nov 29, ovulation 14 days before.
        CyclePrediction p = CyclePrediction.of(
                flowDays("2026-10-04", "2026-10-05", "2026-11-01", "2026-11-02", "2026-11-03"), d("2026-11-10"));
        assertEquals(d("2026-11-01"), p.lastStart);
        assertEquals(28, p.averageLength);
        assertEquals(d("2026-11-29"), p.nextStart);
        assertEquals(d("2026-11-15"), p.ovulation);
        assertEquals(6, p.fertile.size());
        assertTrue(p.fertile.contains(d("2026-11-10")));
        assertTrue(p.fertile.contains(d("2026-11-15")));
        assertFalse(p.fertile.contains(d("2026-11-16")));
        assertEquals(5, p.predicted.size());
        assertTrue(p.predicted.contains(d("2026-11-29")));
        assertTrue(p.predicted.contains(d("2026-12-03")));
        assertEquals(Integer.valueOf(10), p.cycleDay);
        assertEquals(19, p.daysUntilNext());
    }

    @Test
    public void todaysPhase_followsThePrediction() {
        List<PeriodLog> logs = flowDays("2026-10-04", "2026-11-01", "2026-11-02", "2026-11-03");
        assertEquals(CyclePrediction.Phase.MENSTRUAL, CyclePrediction.of(logs, d("2026-11-03")).phaseToday());
        assertEquals(CyclePrediction.Phase.FOLLICULAR, CyclePrediction.of(logs, d("2026-11-07")).phaseToday());
        assertEquals(CyclePrediction.Phase.FERTILE, CyclePrediction.of(logs, d("2026-11-12")).phaseToday());
        assertEquals(CyclePrediction.Phase.OVULATION, CyclePrediction.of(logs, d("2026-11-15")).phaseToday());
        assertEquals(CyclePrediction.Phase.LUTEAL, CyclePrediction.of(logs, d("2026-11-20")).phaseToday());
        assertEquals(CyclePrediction.Phase.LATE, CyclePrediction.of(logs, d("2026-12-03")).phaseToday());
        assertEquals(Integer.valueOf(33), CyclePrediction.of(logs, d("2026-12-03")).cycleDay);
    }

    @Test
    public void cycleDay_countsFromThePeriodStart_notTheLastFlowDay() {
        // On day 3 of a period the cycle day is 3 (the AI plan used to be told 1).
        CyclePrediction p = CyclePrediction.of(flowDays("2026-12-01", "2026-12-02", "2026-12-03"), d("2026-12-03"));
        assertEquals(Integer.valueOf(3), p.cycleDay);
    }

    @Test
    public void nothingLogged_noPrediction() {
        CyclePrediction p = CyclePrediction.of(Collections.singletonList(new PeriodLog("2026-12-01", false, 0, "Cramps")),
                d("2026-12-03"));
        assertNull(p.lastStart);
        assertNull(p.nextStart);
        assertNull(p.cycleDay);
        assertTrue(p.predicted.isEmpty());
        assertNull(p.phaseToday());
        assertEquals(1, p.logsByDate.size());
    }

    @Test
    public void sameAnswerInEveryTimeZone() {
        TimeZone original = TimeZone.getDefault();
        try {
            for (String zone : new String[]{"America/Los_Angeles", "UTC", "Asia/Kolkata", "Pacific/Auckland"}) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone));
                CyclePrediction p = CyclePrediction.of(flowDays("2026-10-04", "2026-11-01"), d("2026-11-10"));
                assertEquals(zone, d("2026-11-01"), p.lastStart);
                assertEquals(zone, d("2026-11-29"), p.nextStart);
            }
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void symptoms_countedAndRanked() {
        List<PeriodLog> logs = Arrays.asList(
                new PeriodLog("2026-11-01", true, 2, "Cramps, Headache"),
                new PeriodLog("2026-11-02", true, 2, "Cramps"),
                new PeriodLog("2026-11-03", false, 0, "None"),
                new PeriodLog("2026-11-04", false, 0, ""));
        List<CyclePrediction.SymptomCount> top = CyclePrediction.topSymptoms(logs, 8);
        assertEquals(2, top.size());
        assertEquals("Cramps", top.get(0).name());
        assertEquals(2, top.get(0).count());
        assertEquals("Headache", top.get(1).name());
    }
    @Test
    public void ownAverage_onlyWithTwoPeriodsAndAPlausibleLength() {
        assertFalse(CyclePrediction.of(flowDays("2026-11-01"), d("2026-11-10")).ownAverage);
        assertTrue(CyclePrediction.of(flowDays("2026-10-02", "2026-11-01"), d("2026-11-10")).ownAverage);
        // 60 days apart is not a plausible cycle, so the 28-day default is used.
        CyclePrediction gap = CyclePrediction.of(flowDays("2026-09-02", "2026-11-01"), d("2026-11-10"));
        assertFalse(gap.ownAverage);
        assertEquals(28, gap.averageLength);
    }

    @Test
    public void daysLate_countsFromThePredictedStart() {
        List<PeriodLog> logs = flowDays("2026-11-01"); // next expected Nov 29
        assertEquals(0, CyclePrediction.of(logs, d("2026-11-28")).daysLate());
        assertEquals(0, CyclePrediction.of(logs, d("2026-11-29")).daysLate());
        assertEquals(6, CyclePrediction.of(logs, d("2026-12-05")).daysLate());
        assertEquals(0, CyclePrediction.of(new ArrayList<>(), d("2026-12-05")).daysLate());
    }

    // --- Wheel ---

    @Test
    public void wheel_showsEachDayOfTheCycleByPhase() {
        CyclePrediction p = CyclePrediction.of(
                flowDays("2026-01-01", "2026-01-02", "2026-01-03", "2026-01-04", "2026-01-05"), d("2026-01-14"));
        CyclePrediction.Phase[] wheel = p.wheel();
        assertEquals(28, wheel.length);
        for (int i = 0; i < 5; i++) assertEquals(CyclePrediction.Phase.MENSTRUAL, wheel[i]);
        assertEquals(CyclePrediction.Phase.FOLLICULAR, wheel[8]);
        for (int i = 9; i < 14; i++) assertEquals(CyclePrediction.Phase.FERTILE, wheel[i]);
        assertEquals("ovulation 14 days before the next start (Jan 29)", CyclePrediction.Phase.OVULATION, wheel[14]);
        assertEquals(CyclePrediction.Phase.LUTEAL, wheel[27]);
        assertEquals(13, p.wheelToday());
    }

    @Test
    public void wheel_hasNoTodayWhenLate() {
        CyclePrediction p = CyclePrediction.of(flowDays("2026-01-01", "2026-01-02"), d("2026-02-03"));
        assertEquals(28, p.wheel().length);
        assertEquals(-1, p.wheelToday());
    }

    @Test
    public void wheel_isEmptyWithoutAPeriod() {
        CyclePrediction p = CyclePrediction.of(Collections.emptyList(), d("2026-02-03"));
        assertEquals(0, p.wheel().length);
        assertEquals(-1, p.wheelToday());
    }

    @Test
    public void periodDays_usesTheLoggedDaysOrFiveForOneDay() {
        assertEquals(5, CyclePrediction.of(flowDays("2026-01-01"), d("2026-01-10")).periodDays());
        assertEquals(3, CyclePrediction.of(flowDays("2026-01-01", "2026-01-02", "2026-01-03"), d("2026-01-10")).periodDays());
        assertEquals(5, CyclePrediction.of(Collections.emptyList(), d("2026-01-10")).periodDays());
    }

    @Test
    public void glance_givesTheDayAndDaysUntilTheNextPeriod() {
        CyclePrediction.Glance g = CyclePrediction.glance(flowDays("2026-01-01", "2026-01-02"), d("2026-01-10"));
        assertEquals(Integer.valueOf(10), g.day());
        assertEquals(d("2026-01-29"), g.next());
        assertEquals(Long.valueOf(19), g.daysUntilNext());
    }

    @Test
    public void glance_isNegativeWhenThePeriodIsLate() {
        CyclePrediction.Glance g = CyclePrediction.glance(flowDays("2026-01-01"), d("2026-02-02"));
        assertEquals(Long.valueOf(-4), g.daysUntilNext());
    }

    @Test
    public void glance_isEmptyWithNothingLogged() {
        CyclePrediction.Glance g = CyclePrediction.glance(Collections.emptyList(), d("2026-01-10"));
        assertNull(g.day());
        assertNull(g.next());
        assertNull(g.daysUntilNext());
    }
}
