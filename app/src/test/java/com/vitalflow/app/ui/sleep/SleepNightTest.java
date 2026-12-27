package com.vitalflow.app.ui.sleep;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalTime;

public class SleepNightTest {

    @Test
    public void aNightAcrossMidnight_endsTheNextMorning() {
        SleepNight n = new SleepNight(LocalDate.of(2026, 12, 26), LocalTime.of(23, 15), LocalTime.of(6, 35));
        assertEquals(440, n.minutes());
        assertEquals(LocalDate.of(2026, 12, 27), n.morning());
        assertEquals("7h 20m", n.stored());
        assertEquals("23:15", n.storedStart());
        assertEquals("06:35", n.storedEnd());
        assertFalse(n.unusual());
    }

    @Test
    public void goingToBedAfterMidnight_stillBelongsToThatNight() {
        SleepNight n = new SleepNight(LocalDate.of(2026, 12, 26), LocalTime.of(1, 30), LocalTime.of(8, 0));
        assertEquals(390, n.minutes());
        assertEquals(LocalDate.of(2026, 12, 27), n.morning());
    }

    @Test
    public void aDaytimeSleep_endsTheSameDay() {
        SleepNight n = new SleepNight(LocalDate.of(2026, 12, 26), LocalTime.of(13, 0), LocalTime.of(15, 30));
        assertEquals(150, n.minutes());
        assertEquals(LocalDate.of(2026, 12, 26), n.morning());
    }

    @Test
    public void veryShortOrVeryLong_isAskedAbout() {
        assertTrue(new SleepNight(LocalDate.of(2026, 12, 26), LocalTime.of(23, 0), LocalTime.of(23, 20)).unusual());
        assertTrue(new SleepNight(LocalDate.of(2026, 12, 26), LocalTime.of(18, 0), LocalTime.of(11, 0)).unusual());
        assertTrue("same time means nothing slept",
                new SleepNight(LocalDate.of(2026, 12, 26), LocalTime.of(23, 0), LocalTime.of(23, 0)).unusual());
    }

    @Test
    public void storedTimes_readBack() {
        assertEquals(LocalTime.of(23, 15), SleepNight.time("23:15"));
        assertEquals(null, SleepNight.time(""));
        assertEquals(null, SleepNight.time("late"));
    }
}
