package com.vitalflow.app.data.repair;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Locale;

/** Values written by older versions on phones in other languages, and what they become. */
public class StoredDateRepairTest {

    @Test
    public void dayKey_alreadyIso_unchanged() {
        assertEquals("2026-12-01", StoredDateRepair.dayKey("2026-12-01"));
    }

    @Test
    public void dayKey_localDigitsAndBuddhistYear_becomeIso() {
        assertEquals("2026-12-01", StoredDateRepair.dayKey("๒๕๖๙-๑๒-๐๑")); // Thai digits, Buddhist 2569
        assertEquals("2026-12-01", StoredDateRepair.dayKey("2569-12-01"));
        assertEquals("2026-12-01", StoredDateRepair.dayKey("٢٠٢٦-١٢-٠١"));
    }

    @Test
    public void dayKey_unrecognised_isNull() {
        assertNull(StoredDateRepair.dayKey("yesterday"));
        assertNull(StoredDateRepair.dayKey("2026-13-40"));
        assertNull(StoredDateRepair.dayKey(null));
    }

    @Test
    public void timestamp_keepsTheTimeAndFixesTheDate() {
        assertEquals("2026-12-01 08:45:00", StoredDateRepair.timestamp("2569-12-01 ๐๘:๔๕:๐๐"));
        assertEquals("2026-12-01 08:45:00", StoredDateRepair.timestamp("2026-12-01 08:45:00"));
        // The old daily heart-rate entry stored only the day.
        assertEquals("2026-12-01", StoredDateRepair.timestamp("2026-12-01"));
        assertNull(StoredDateRepair.timestamp("Today, 3:45 PM"));
    }

    @Test
    public void medDate_screenFormat_becomesIso() {
        assertEquals("2026-12-31", StoredDateRepair.medDate("Dec 31, 2026", Locale.US));
        assertEquals("2026-12-31", StoredDateRepair.medDate("31 déc. 2026", Locale.FRANCE));
        // Written on an English phone, repaired after switching the phone to French.
        assertEquals("2026-12-31", StoredDateRepair.medDate("Dec 31, 2026", Locale.FRANCE));
    }

    @Test
    public void medDate_keepsForeverAndIso() {
        assertEquals("Forever", StoredDateRepair.medDate("Forever", Locale.US));
        assertEquals("2026-12-31", StoredDateRepair.medDate("2026-12-31", Locale.US));
        assertNull(StoredDateRepair.medDate("someday", Locale.US));
    }

    @Test
    public void doseTime_localDigits_becomeAscii() {
        assertEquals("09:30 PM", StoredDateRepair.doseTime("٠٩:٣٠ PM"));
        assertEquals("08:00 AM", StoredDateRepair.doseTime("8:00 am"));
        assertEquals("08:00 AM", StoredDateRepair.doseTime("08:00"));
        assertEquals("08:30 PM", StoredDateRepair.doseTime("20:30"));
        assertNull(StoredDateRepair.doseTime("Morning"));
    }

    @Test
    public void clock_localDigits_becomeAscii() {
        assertEquals("19:05", StoredDateRepair.clock("۱۹:۰۵"));
        assertNull(StoredDateRepair.clock("soon"));
    }
}
