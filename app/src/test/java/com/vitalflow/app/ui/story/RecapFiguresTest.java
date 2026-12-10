package com.vitalflow.app.ui.story;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.DailyHealth;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** The month's figures for the recap: totals, and averages over the days that have a value. */
public class RecapFiguresTest {

    private static DailyHealth day(String date, int water, int steps) {
        return new DailyHealth(date, water, 2000, steps, "0h 0m", 0);
    }

    @Test
    public void totalsAndAveragesCountOnlyDaysWithAValue() {
        RecapFigures f = RecapFigures.of(Arrays.asList(
                day("2026-11-01", 2000, 8000),
                day("2026-11-02", 1500, 0),
                day("2026-11-03", 0, 6000)));
        assertEquals(3500, f.waterMl());
        assertEquals(1750, f.waterPerDayMl());
        assertEquals(14000, f.steps());
        assertEquals(7000, f.stepsPerDay());
        assertTrue(f.hasData());
    }

    @Test
    public void noLogsIsNoData() {
        RecapFigures f = RecapFigures.of(Collections.emptyList());
        assertFalse(f.hasData());
        assertEquals(0, f.waterPerDayMl());
        assertEquals(0, f.stepsPerDay());
    }

    @Test
    public void daysWithNothingLoggedAreNoData() {
        assertFalse(RecapFigures.of(Collections.singletonList(day("2026-11-01", 0, 0))).hasData());
    }

    @Test
    public void litresKeepOneDecimal() {
        assertEquals("1.9", RecapFigures.litres(1900, java.util.Locale.ENGLISH));
        assertEquals("58", RecapFigures.litres(58000, java.util.Locale.ENGLISH));
        assertEquals("0.5", RecapFigures.litres(450, java.util.Locale.ENGLISH));
    }
}
