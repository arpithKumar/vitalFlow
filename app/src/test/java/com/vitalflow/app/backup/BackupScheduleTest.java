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
}
