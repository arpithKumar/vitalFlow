package com.vitalflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class RecurrenceTest {

    private static final LocalDate START_TUE = LocalDate.of(2026, 12, 1); // a Tuesday

    @Test
    public void parseAndFormat_roundTrip() {
        assertEquals("every_days:2", Recurrence.parse("every_days:2").format());
        assertEquals("every_weeks:3", Recurrence.parse("every_weeks:3").format());
        assertEquals("monthly:31", Recurrence.parse("monthly:31").format());
    }

    @Test
    public void parse_emptyOrUnknown_isNull_soDaysOfTheWeekApply() {
        assertNull(Recurrence.parse(null));
        assertNull(Recurrence.parse(""));
        assertNull(Recurrence.parse("fortnightly"));
        assertNull(Recurrence.parse("every_days:0"));
        assertNull(Recurrence.parse("monthly:32"));
    }

    @Test
    public void everyFewDays_countsFromTheStartDate() {
        Recurrence every2 = Recurrence.parse("every_days:2");
        assertTrue(every2.isDue(START_TUE, START_TUE, null));
        assertFalse(every2.isDue(START_TUE.plusDays(1), START_TUE, null));
        assertTrue(every2.isDue(START_TUE.plusDays(2), START_TUE, null));
        assertTrue(every2.isDue(START_TUE.plusDays(30), START_TUE, null));
    }

    @Test
    public void everyFewWeeks_onTheChosenDays() {
        Recurrence every2 = Recurrence.parse("every_weeks:2");
        LocalDate monThisWeek = LocalDate.of(2026, 11, 30);
        // Week of the start date counts as week 0: Thursday 3 Dec is due, Thursday 10 Dec is not.
        assertTrue(every2.isDue(LocalDate.of(2026, 12, 3), START_TUE, "Thu"));
        assertFalse(every2.isDue(LocalDate.of(2026, 12, 10), START_TUE, "Thu"));
        assertTrue(every2.isDue(LocalDate.of(2026, 12, 17), START_TUE, "Thu"));
        assertFalse(every2.isDue(LocalDate.of(2026, 12, 16), START_TUE, "Thu")); // not a chosen day
        assertTrue(every2.isDue(monThisWeek.plusWeeks(2), START_TUE, "Mon,Thu"));
    }

    @Test
    public void everyFewWeeks_withoutChosenDays_usesTheStartDatesWeekday() {
        Recurrence every2 = Recurrence.parse("every_weeks:2");
        assertTrue(every2.isDue(START_TUE.plusWeeks(2), START_TUE, null));
        assertFalse(every2.isDue(START_TUE.plusWeeks(1), START_TUE, "Everyday"));
    }

    @Test
    public void monthly_onThatDate_orTheLastDayOfShortMonths() {
        Recurrence on31 = Recurrence.parse("monthly:31");
        assertTrue(on31.isDue(LocalDate.of(2026, 12, 31), START_TUE, null));
        assertTrue(on31.isDue(LocalDate.of(2027, 2, 28), START_TUE, null));
        assertTrue(on31.isDue(LocalDate.of(2028, 2, 29), START_TUE, null)); // leap year
        assertFalse(on31.isDue(LocalDate.of(2027, 2, 27), START_TUE, null));
        assertTrue(Recurrence.parse("monthly:1").isDue(LocalDate.of(2027, 1, 1), START_TUE, null));
    }

    @Test
    public void withoutAReadableStartDate_everyFewDaysCountsFromItsFirstDueDay() {
        // Never hide a medication because of a bad date: count from the day being asked about.
        assertTrue(Recurrence.parse("every_days:3").isDue(START_TUE, null, null));
    }
}
