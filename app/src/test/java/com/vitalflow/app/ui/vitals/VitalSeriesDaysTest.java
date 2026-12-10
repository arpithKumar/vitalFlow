package com.vitalflow.app.ui.vitals;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.Vital;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

public class VitalSeriesDaysTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    private static Vital hr(String when, String value) {
        long ts = LocalDateTime.parse(when).atZone(ZONE).toInstant().toEpochMilli();
        return new Vital("Heart Rate", value, null, "bpm", when, ts, "", "");
    }

    @Test
    public void days_giveAverageLowestHighestAndCount_oldestFirst() {
        List<Vital> v = List.of(hr("2026-12-09T08:00", "60"), hr("2026-12-09T20:00", "80"),
                hr("2026-12-10T09:00", "70"));
        List<VitalSeries.Day> days = VitalSeries.of(v, VitalType.HEART_RATE, 0).days(ZONE);

        assertEquals(2, days.size());
        VitalSeries.Day first = days.get(0);
        assertEquals(LocalDate.parse("2026-12-09"), first.date());
        assertEquals(70f, first.average(), 0.001f);
        assertEquals(60f, first.min(), 0.001f);
        assertEquals(80f, first.max(), 0.001f);
        assertEquals(2, first.count());
        assertEquals(1, days.get(1).count());
    }

    @Test
    public void dayOf_findsTheDayHoldingAReading() {
        Vital late = hr("2026-12-09T23:30", "90");
        List<VitalSeries.Day> days = VitalSeries.of(List.of(hr("2026-12-09T08:00", "60"), late,
                hr("2026-12-10T00:30", "70")), VitalType.HEART_RATE, 0).days(ZONE);
        assertEquals(0, VitalSeries.dayOf(days, late));
    }

    @Test
    public void perDay_whenTwoOrMoreReadingsADayOnAverage() {
        List<Vital> hourly = new ArrayList<>();
        for (int h = 0; h < 24; h++) hourly.add(hr(String.format("2026-12-10T%02d:00", h), "70"));
        assertTrue(VitalSeries.of(hourly, VitalType.HEART_RATE, 0).perDay(ZONE));

        List<Vital> twiceADay = List.of(hr("2026-12-09T08:00", "60"), hr("2026-12-09T20:00", "61"),
                hr("2026-12-10T08:00", "62"), hr("2026-12-10T20:00", "63"));
        assertTrue(VitalSeries.of(twiceADay, VitalType.HEART_RATE, 0).perDay(ZONE));
    }

    @Test
    public void readingByReading_whenAboutOneADay() {
        List<Vital> v = List.of(hr("2026-12-08T08:00", "60"), hr("2026-12-09T08:00", "62"),
                hr("2026-12-09T21:00", "64"), hr("2026-12-10T08:00", "61"));
        assertFalse(VitalSeries.of(v, VitalType.HEART_RATE, 0).perDay(ZONE));
        assertFalse(VitalSeries.of(new ArrayList<>(), VitalType.HEART_RATE, 0).perDay(ZONE));
    }
}
