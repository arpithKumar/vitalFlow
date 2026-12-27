package com.vitalflow.app.backup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;

public class BackupScheduleTest {

    @Test
    public void oldSettingsKeepTheirMeaning() {
        assertEquals(BackupSchedule.Frequency.OFF, BackupSchedule.Frequency.fromSaved("Manual (Off)"));
        assertEquals(BackupSchedule.Frequency.DAILY, BackupSchedule.Frequency.fromSaved("Daily"));
        assertEquals(BackupSchedule.Frequency.WEEKLY, BackupSchedule.Frequency.fromSaved("Weekly"));
        assertEquals(BackupSchedule.Frequency.MONTHLY, BackupSchedule.Frequency.fromSaved("Monthly"));
        assertEquals(BackupSchedule.Frequency.OFF, BackupSchedule.Frequency.fromSaved(null));
        assertEquals(BackupSchedule.Frequency.OFF, BackupSchedule.Frequency.fromSaved("nonsense"));
    }

    @Test
    public void savedNamesRoundTrip() {
        for (BackupSchedule.Frequency f : BackupSchedule.Frequency.values()) {
            assertEquals(f, BackupSchedule.Frequency.fromSaved(f.saved));
        }
    }

    @Test
    public void intervals() {
        assertEquals(1, BackupSchedule.Frequency.DAILY.days);
        assertEquals(7, BackupSchedule.Frequency.WEEKLY.days);
        assertEquals(30, BackupSchedule.Frequency.MONTHLY.days);
        assertFalse(BackupSchedule.Frequency.OFF.isOn());
        assertTrue(BackupSchedule.Frequency.DAILY.isOn());
    }

    @Test
    public void firstRunIsTheNextTimeOfDay() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 3, 20, 30);
        assertEquals(Duration.ofHours(5).plusMinutes(30), BackupSchedule.untilNext(now, LocalTime.of(2, 0)));
        assertEquals(Duration.ofMinutes(30), BackupSchedule.untilNext(now, LocalTime.of(21, 0)));
        // Exactly now: run in a day, not immediately.
        assertEquals(Duration.ofDays(1), BackupSchedule.untilNext(now, LocalTime.of(20, 30)));
    }

    @Test
    public void defaultTimeIsTwoAm() {
        assertEquals(LocalTime.of(2, 0), BackupSchedule.parseTime(null));
        assertEquals(LocalTime.of(2, 0), BackupSchedule.parseTime("bad"));
        assertEquals(LocalTime.of(23, 15), BackupSchedule.parseTime("23:15"));
    }

    private static final LocalTime AT = LocalTime.of(2, 0);
    private static LocalDateTime dec(int day, int hour, int minute) {
        return LocalDateTime.of(2026, 12, day, hour, minute);
    }

    @Test
    public void nextRun_isTheNextChosenTime() {
        assertEquals(dec(27, 2, 0), BackupSchedule.nextRun(dec(26, 23, 0), AT, BackupSchedule.Frequency.DAILY, null));
        assertEquals(dec(28, 2, 0), BackupSchedule.nextRun(dec(27, 2, 0), AT, BackupSchedule.Frequency.DAILY, null));
    }

    @Test
    public void nextRun_staysOnTheChosenTime_evenWhenARunWasLate() {
        // The 02:00 run only got to go at 09:40: the next one is still at 02:00, not 09:40.
        assertEquals(dec(28, 2, 0), BackupSchedule.nextRun(dec(27, 9, 40), AT, BackupSchedule.Frequency.DAILY, dec(27, 9, 41)));
    }

    @Test
    public void nextRun_weekly_countsFromTheLastBackup() {
        assertEquals(dec(27, 2, 0).plusDays(7),
                BackupSchedule.nextRun(dec(27, 2, 1), AT, BackupSchedule.Frequency.WEEKLY, dec(27, 2, 1)));
        // Backed up by hand two days ago: the weekly one comes five days later, not tonight.
        assertEquals(dec(30, 2, 0),
                BackupSchedule.nextRun(dec(25, 12, 0), AT, BackupSchedule.Frequency.WEEKLY, dec(23, 12, 0)));
        // A week has passed since the last one: tonight.
        assertEquals(dec(27, 2, 0),
                BackupSchedule.nextRun(dec(26, 12, 0), AT, BackupSchedule.Frequency.WEEKLY, dec(10, 12, 0)));
    }
}
