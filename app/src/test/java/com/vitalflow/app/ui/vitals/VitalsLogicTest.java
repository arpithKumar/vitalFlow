package com.vitalflow.app.ui.vitals;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import com.vitalflow.app.data.entity.Vital;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

public class VitalsLogicTest {

    private static Vital vital(String type, String v1, String v2, long time, String tags) {
        return new Vital(type, v1, v2, "x", "2026-12-07 10:00:00", time, tags, null);
    }

    // --- Types as stored (shared with Health Connect, Home and the PDF) ---

    @Test
    public void types_readTheStoredNames() {
        assertSame(VitalType.HEART_RATE, VitalType.of("Heart Rate"));
        assertSame(VitalType.BLOOD_PRESSURE, VitalType.of("Blood Pressure"));
        assertSame(VitalType.SPO2, VitalType.of("Oxygen (SpO2)"));
        assertSame(VitalType.WEIGHT, VitalType.of("Weight"));
        assertNull(VitalType.of("Temperature"));
        assertNull(VitalType.of(null));
    }

    // --- What may be saved ---

    @Test
    public void input_acceptsSensibleReadings_andTidiesThem() {
        VitalInput.Result hr = VitalInput.check(VitalType.HEART_RATE, " 72 ", "");
        assertEquals(VitalInput.Error.NONE, hr.error());
        assertEquals("72", hr.value1());
        assertNull(hr.value2());
        VitalInput.Result kg = VitalInput.check(VitalType.WEIGHT, "64,25", null);
        assertEquals(VitalInput.Error.NONE, kg.error());
        assertEquals("64.3", kg.value1());
        VitalInput.Result bp = VitalInput.check(VitalType.BLOOD_PRESSURE, "118", "76");
        assertEquals("118", bp.value1());
        assertEquals("76", bp.value2());
    }

    @Test
    public void input_refusesWhatCannotBeAReading() {
        assertEquals(VitalInput.Error.EMPTY, VitalInput.check(VitalType.HEART_RATE, "", null).error());
        assertEquals(VitalInput.Error.NOT_A_NUMBER, VitalInput.check(VitalType.HEART_RATE, "fast", null).error());
        assertEquals(VitalInput.Error.OUT_OF_RANGE, VitalInput.check(VitalType.HEART_RATE, "9999", null).error());
        assertEquals(VitalInput.Error.OUT_OF_RANGE, VitalInput.check(VitalType.SPO2, "101", null).error());
        assertEquals(VitalInput.Error.NOT_A_NUMBER, VitalInput.check(VitalType.SPO2, "97.5", null).error());
        assertEquals(VitalInput.Error.DIASTOLIC_MISSING, VitalInput.check(VitalType.BLOOD_PRESSURE, "120", " ").error());
        assertEquals(VitalInput.Error.DIASTOLIC_NOT_LOWER, VitalInput.check(VitalType.BLOOD_PRESSURE, "80", "90").error());
        assertEquals(VitalInput.Error.DIASTOLIC_OUT_OF_RANGE, VitalInput.check(VitalType.BLOOD_PRESSURE, "120", "200").error());
        assertEquals(VitalInput.Error.DIASTOLIC_OUT_OF_RANGE, VitalInput.check(VitalType.BLOOD_PRESSURE, "120", "low").error());
        assertEquals(VitalInput.Error.OUT_OF_RANGE, VitalInput.check(VitalType.BLOOD_PRESSURE, "300", "80").error());
    }

    // --- The chart: one type, a time range, oldest first; BP charts the systolic ---

    @Test
    public void series_oneTypeInRange_oldestFirst_withSummary() {
        List<Vital> newestFirst = Arrays.asList(
                vital("Heart Rate", "80", null, 3000, null),
                vital("Blood Pressure", "120", "80", 2500, null),
                vital("Heart Rate", "60", null, 2000, null),
                vital("Heart Rate", "abc", null, 1500, null),
                vital("Heart Rate", "100", null, 500, null));
        VitalSeries s = VitalSeries.of(newestFirst, VitalType.HEART_RATE, 1000);

        assertEquals(2, s.points().size());
        assertEquals(2000, s.points().get(0).time());
        assertEquals(80f, s.points().get(1).value(), 0f);
        assertEquals(70f, s.average(), 0f);
        assertEquals(60f, s.min(), 0f);
        assertEquals(80f, s.max(), 0f);

        VitalSeries bp = VitalSeries.of(newestFirst, VitalType.BLOOD_PRESSURE, 0);
        assertEquals(120f, bp.points().get(0).value(), 0f);
    }

    @Test
    public void series_emptyWhenNothingMatches() {
        VitalSeries s = VitalSeries.of(Arrays.asList(vital("Weight", "64", null, 10, null)), VitalType.SPO2, 0);
        assertEquals(0, s.points().size());
    }

    // --- The tip under the chart, about the latest reading ---

    @Test
    public void insight_highHeartRate_withAndWithoutMissedMeds() {
        VitalInsight a = VitalInsight.of(vital("Heart Rate", "112", null, 1, "Missed Meds, Stressed"));
        assertEquals(VitalInsight.Message.HR_HIGH_MISSED_MEDS, a.message());
        assertEquals(VitalInsight.Kind.ATTENTION, a.kind());
        assertEquals(112, a.value());
        assertEquals(VitalInsight.Message.HR_HIGH, VitalInsight.of(vital("Heart Rate", "104", null, 1, null)).message());
        VitalInsight ok = VitalInsight.of(vital("Heart Rate", "72", null, 1, null));
        assertEquals(VitalInsight.Message.HR_SLEEP_TIP, ok.message());
        assertEquals(VitalInsight.Kind.TIP, ok.kind());
    }

    @Test
    public void insight_lowOxygen_twoLevels_andNothingOtherwise() {
        assertEquals(VitalInsight.Message.SPO2_LOW, VitalInsight.of(vital("Oxygen (SpO2)", "93", null, 1, null)).message());
        assertEquals(VitalInsight.Message.SPO2_VERY_LOW, VitalInsight.of(vital("Oxygen (SpO2)", "88", null, 1, null)).message());
        assertNull(VitalInsight.of(vital("Oxygen (SpO2)", "98", null, 1, null)));
        assertNull(VitalInsight.of(vital("Weight", "64", null, 1, null)));
        assertNull(VitalInsight.of(vital("Heart Rate", "fast", null, 1, null)));
        assertNull(VitalInsight.of(null));
    }

    // --- When a reading was taken, in words ---

    @Test
    public void readingTime_todayYesterdayThisWeekEarlier() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 7, 14, 0); // Monday
        assertEquals(ReadingTime.Day.TODAY, ReadingTime.day(LocalDateTime.of(2026, 12, 7, 0, 5), now));
        assertEquals(ReadingTime.Day.YESTERDAY, ReadingTime.day(LocalDateTime.of(2026, 12, 6, 23, 0), now));
        assertEquals(ReadingTime.Day.THIS_WEEK, ReadingTime.day(LocalDateTime.of(2026, 12, 2, 9, 0), now));
        assertEquals(ReadingTime.Day.EARLIER, ReadingTime.day(LocalDateTime.of(2026, 11, 30, 9, 0), now));
    }

    // --- Time range of the chart: 1W / 1M / 3M / All ---

    @Test
    public void range_includesReadingsJustInside_andLeavesOutJustOutside() {
        long now = 1_000L * 24 * 60 * 60 * 1000; // any fixed "now"
        long day = 24L * 60 * 60 * 1000;
        List<Vital> readings = Arrays.asList(
                vital("Heart Rate", "70", null, now - 6 * day, null),
                vital("Heart Rate", "71", null, now - 8 * day, null),
                vital("Heart Rate", "72", null, now - 29 * day, null),
                vital("Heart Rate", "73", null, now - 31 * day, null),
                vital("Heart Rate", "74", null, now - 89 * day, null),
                vital("Heart Rate", "75", null, now - 91 * day, null),
                vital("Heart Rate", "76", null, now - 400 * day, null));
        assertEquals(1, VitalSeries.of(readings, VitalType.HEART_RATE, VitalRange.WEEK.since(now)).points().size());
        assertEquals(3, VitalSeries.of(readings, VitalType.HEART_RATE, VitalRange.MONTH.since(now)).points().size());
        assertEquals(5, VitalSeries.of(readings, VitalType.HEART_RATE, VitalRange.THREE_MONTHS.since(now)).points().size());
        assertEquals(7, VitalSeries.of(readings, VitalType.HEART_RATE, VitalRange.ALL.since(now)).points().size());
    }

    @Test
    public void range_smallestThatShowsAReading() {
        long now = 1_000L * 24 * 60 * 60 * 1000;
        long day = 24L * 60 * 60 * 1000;
        assertSame(VitalRange.WEEK, VitalRange.toShow(now - 2 * day, now));
        assertSame(VitalRange.MONTH, VitalRange.toShow(now - 20 * day, now));
        assertSame(VitalRange.THREE_MONTHS, VitalRange.toShow(now - 60 * day, now));
        assertSame(VitalRange.ALL, VitalRange.toShow(now - 200 * day, now));
    }
}
