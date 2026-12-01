package com.vitalflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.Locale;

/** Stored dates and times must look the same whatever language the phone uses. */
public class DateKeysTest {

    private Locale saved;

    @Before
    public void useAThaiPhoneWithThaiDigits() {
        saved = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("th-TH-u-ca-buddhist-nu-thai"));
    }

    @After
    public void restore() {
        Locale.setDefault(saved);
    }

    @Test
    public void day_isIsoWithWesternYearAndDigits() {
        assertEquals("2026-12-01", DateKeys.day(LocalDate.of(2026, 12, 1)));
    }

    @Test
    public void parseDay_readsIsoAndRejectsAnythingElse() {
        assertEquals(LocalDate.of(2026, 2, 3), DateKeys.parseDay("2026-02-03"));
        assertNull(DateKeys.parseDay("Feb 3, 2026"));
        assertNull(DateKeys.parseDay(null));
    }

    @Test
    public void weekday_isTheEnglishShortNameTheMedicationScheduleStores() {
        assertEquals("Tue", DateKeys.weekday(LocalDate.of(2026, 12, 1)));
        assertEquals("Sun", DateKeys.weekday(LocalDate.of(2026, 12, 6)));
    }

    @Test
    public void timestampAndClock_useWesternDigits() {
        assertEquals("2026-12-01 07:05:09", DateKeys.timestamp(LocalDateTime.of(2026, 12, 1, 7, 5, 9)));
        assertEquals("19:05", DateKeys.clock(LocalTime.of(19, 5)));
        assertEquals("2026-12", DateKeys.month(YearMonth.of(2026, 12)));
    }

    @Test
    public void doseTime_isTwelveHourWithEnglishMarker() {
        assertEquals("08:05 AM", DateKeys.doseTime(LocalTime.of(8, 5)));
        assertEquals("12:00 PM", DateKeys.doseTime(LocalTime.NOON));
        assertEquals("12:30 AM", DateKeys.doseTime(LocalTime.of(0, 30)));
    }

    @Test
    public void parseDoseTime_acceptsWhatOlderVersionsStored() {
        assertEquals(LocalTime.of(20, 15), DateKeys.parseDoseTime("08:15 PM"));
        assertEquals(LocalTime.of(8, 15), DateKeys.parseDoseTime("8:15 am"));
        assertEquals(LocalTime.of(0, 5), DateKeys.parseDoseTime("12:05 AM"));
        // Arabic-Indic digits, as String.format wrote them on an Arabic phone.
        assertEquals(LocalTime.of(9, 30), DateKeys.parseDoseTime("٠٩:٣٠ AM"));
        // 24-hour times, as a spreadsheet import can hold them.
        assertEquals(LocalTime.of(8, 0), DateKeys.parseDoseTime("08:00"));
        assertEquals(LocalTime.of(20, 30), DateKeys.parseDoseTime("20:30"));
        assertNull(DateKeys.parseDoseTime("25:00"));
        assertNull(DateKeys.parseDoseTime("Morning"));
        assertNull(DateKeys.parseDoseTime(null));
    }

    @Test
    public void asciiDigits_convertsAnyScript() {
        assertEquals("2569-12-01", DateKeys.asciiDigits("๒๕๖๙-๑๒-๐๑"));
        assertEquals("12:30", DateKeys.asciiDigits("۱۲:۳۰"));
    }
}
