package com.vitalflow.app.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public class ReminderTimesTest {

    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");
    private static final ZoneId LONDON = ZoneId.of("Europe/London");

    private static ZonedDateTime at(int day, int hour, int minute) {
        return ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, KOLKATA);
    }

    // --- Daily reminders (health nudges, sleep, report, workout) ---

    @Test
    public void daily_laterToday_ringsToday() {
        assertEquals(at(1, 20, 0), ReminderTimes.nextDaily(20 * 60, at(1, 10, 0)));
    }

    @Test
    public void daily_passedOrNow_ringsTomorrow() {
        assertEquals(at(2, 8, 0), ReminderTimes.nextDaily(8 * 60, at(1, 10, 0)));
        // Rung at 08:00 exactly: the next one is tomorrow, never the same minute again.
        assertEquals(at(2, 8, 0), ReminderTimes.nextDaily(8 * 60, at(1, 8, 0)));
    }

    @Test
    public void daily_keepsTheClockTimeOverDaylightSaving() {
        // London moves to summer time on Sunday 28 March 2027: 09:00 stays 09:00 on the clock.
        ZonedDateTime saturday = ZonedDateTime.of(2027, 3, 27, 10, 0, 0, 0, LONDON);
        assertEquals(ZonedDateTime.of(2027, 3, 28, 9, 0, 0, 0, LONDON), ReminderTimes.nextDaily(9 * 60, saturday));
    }

    // --- Water: every N minutes, quiet overnight ---

    @Test
    public void water_everyInterval() {
        assertEquals(at(1, 11, 30), ReminderTimes.nextWater(90, at(1, 10, 0)));
    }

    @Test
    public void water_onTheWholeMinute() {
        // Rung a little late: the next one does not drift.
        assertEquals(at(1, 10, 15), ReminderTimes.nextWater(15, at(1, 10, 0).plusNanos(53_000_000)));
    }

    @Test
    public void water_inQuietHours_waitsForTheMorning() {
        // 21:30 + 1 h = 22:30, quiet → 07:00 next day.
        assertEquals(at(2, 7, 0), ReminderTimes.nextWater(60, at(1, 21, 30)));
        // Set at 02:00 → 03:00 is quiet → 07:00 the same day.
        assertEquals(at(1, 7, 0), ReminderTimes.nextWater(60, at(1, 2, 0)));
    }

    @Test
    public void water_quietEdges() {
        // 21:00 + 1 h = 22:00: quiet starts at 22:00.
        assertEquals(at(2, 7, 0), ReminderTimes.nextWater(60, at(1, 21, 0)));
        // 06:30 + 30 min = 07:00: quiet is over.
        assertEquals(at(1, 7, 0), ReminderTimes.nextWater(30, at(1, 6, 30)));
    }

    @Test
    public void quiet_overnightAndDaytimeWindows() {
        LocalTime from = LocalTime.of(22, 0), until = LocalTime.of(7, 0);
        assertTrue(ReminderTimes.isQuiet(LocalTime.of(23, 0), from, until));
        assertTrue(ReminderTimes.isQuiet(LocalTime.of(0, 0), from, until));
        assertFalse(ReminderTimes.isQuiet(LocalTime.of(7, 0), from, until));
        assertFalse(ReminderTimes.isQuiet(LocalTime.of(12, 0), from, until));
        // A window inside one day.
        assertTrue(ReminderTimes.isQuiet(LocalTime.of(13, 0), LocalTime.of(12, 0), LocalTime.of(14, 0)));
        assertFalse(ReminderTimes.isQuiet(LocalTime.of(14, 0), LocalTime.of(12, 0), LocalTime.of(14, 0)));
        // No window.
        assertFalse(ReminderTimes.isQuiet(LocalTime.of(9, 0), LocalTime.of(9, 0), LocalTime.of(9, 0)));
    }

    @Test
    public void water_afterRestart_keepsTheTimeAlreadySet() {
        ZonedDateTime now = at(1, 10, 0);
        long set = at(1, 10, 40).toInstant().toEpochMilli();
        assertEquals(at(1, 10, 40), ReminderTimes.waterAfterRestart(set, 60, now));
    }

    @Test
    public void water_afterRestart_missedOrTooFar_startsFromNow() {
        ZonedDateTime now = at(1, 10, 0);
        // Missed while the phone was off.
        assertEquals(at(1, 11, 0), ReminderTimes.waterAfterRestart(at(1, 9, 0).toInstant().toEpochMilli(), 60, now));
        // The clock was set back: never wait longer than one interval.
        assertEquals(at(1, 11, 0), ReminderTimes.waterAfterRestart(at(1, 15, 0).toInstant().toEpochMilli(), 60, now));
        // Nothing set yet.
        assertEquals(at(1, 11, 0), ReminderTimes.waterAfterRestart(0, 60, now));
    }
}
