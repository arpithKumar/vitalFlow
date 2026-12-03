package com.vitalflow.app.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public class ReminderPlanTest {

    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");
    // Tuesday 1 Dec 2026, 10:00.
    private static final ZonedDateTime TUE_10AM = ZonedDateTime.of(2026, 12, 1, 10, 0, 0, 0, KOLKATA);

    @Test
    public void laterToday_ringsToday() {
        assertEquals(ZonedDateTime.of(2026, 12, 1, 20, 0, 0, 0, KOLKATA),
                ReminderPlan.nextTrigger(20 * 60, TUE_10AM, day -> true));
    }

    @Test
    public void alreadyPassedToday_ringsTomorrow() {
        assertEquals(ZonedDateTime.of(2026, 12, 2, 8, 0, 0, 0, KOLKATA),
                ReminderPlan.nextTrigger(8 * 60, TUE_10AM, day -> true));
    }

    @Test
    public void exactlyNow_isTheNextOccurrenceNotThisOne() {
        assertEquals(ZonedDateTime.of(2026, 12, 2, 10, 0, 0, 0, KOLKATA),
                ReminderPlan.nextTrigger(10 * 60, TUE_10AM, day -> true));
    }

    @Test
    public void skipsDaysTheMedicationIsNotDue() {
        // Mondays only: the next one is Monday 7 Dec.
        assertEquals(ZonedDateTime.of(2026, 12, 7, 8, 0, 0, 0, KOLKATA),
                ReminderPlan.nextTrigger(8 * 60, TUE_10AM, day -> day.getDayOfWeek() == DayOfWeek.MONDAY));
    }

    @Test
    public void startsLater_ringsOnTheStartDate() {
        LocalDate start = LocalDate.of(2027, 3, 1);
        assertEquals(ZonedDateTime.of(2027, 3, 1, 8, 0, 0, 0, KOLKATA),
                ReminderPlan.nextTrigger(8 * 60, TUE_10AM, day -> !day.isBefore(start)));
    }

    @Test
    public void ended_neverRings() {
        assertNull(ReminderPlan.nextTrigger(8 * 60, TUE_10AM, day -> false));
    }

    @Test
    public void springForward_aMissingTimeRingsAfterTheGap() {
        // New York skips 02:00-03:00 on 8 Mar 2026; a 02:30 dose rings at 03:30.
        ZoneId ny = ZoneId.of("America/New_York");
        ZonedDateTime before = ZonedDateTime.of(2026, 3, 8, 0, 0, 0, 0, ny);
        assertEquals(ZonedDateTime.of(2026, 3, 8, 3, 30, 0, 0, ny),
                ReminderPlan.nextTrigger(2 * 60 + 30, before, day -> true));
    }

    @Test
    public void requestCode_isStableAndDiffersPerDose() {
        assertEquals(ReminderPlan.requestCode("med-1", 0), ReminderPlan.requestCode("med-1", 0));
        assertNotEquals(ReminderPlan.requestCode("med-1", 0), ReminderPlan.requestCode("med-1", 1));
        assertNotEquals(ReminderPlan.requestCode("med-1", 0), ReminderPlan.requestCode("med-2", 0));
    }
}
