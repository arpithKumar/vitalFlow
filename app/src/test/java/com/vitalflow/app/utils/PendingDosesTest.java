package com.vitalflow.app.utils;

import static org.junit.Assert.assertEquals;

import com.vitalflow.app.data.entity.Medication;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;

public class PendingDosesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);

    private static Medication med(String doseTimes, int takenToday) {
        Medication m = new Medication();
        m.setName("M");
        m.setDoseTimes(doseTimes);
        m.setFrequencyPerDay(doseTimes.split(",").length);
        m.setTimesTakenToday(takenToday);
        m.setLastActionDate(takenToday > 0 ? DateKeys.day(TODAY) : null);
        m.setStartDate("2026-11-01");
        m.setSelectedDays("Everyday");
        return m;
    }

    private static int at(int hour, Medication... meds) {
        return PendingDoses.countNow(Arrays.asList(meds), LocalDateTime.of(TODAY, LocalTime.of(hour, 0)));
    }

    @Test
    public void countsMedicationsWithADoseLeftInThisPartOfTheDay() {
        Medication morning = med("480", 0);        // 08:00
        Medication evening = med("1200", 0);       // 20:00
        assertEquals(1, at(9, morning, evening));
        assertEquals(1, at(20, morning, evening));
        assertEquals(0, at(22, morning, evening)); // 22:00 is Night; the 20:00 dose is an Evening one
        assertEquals(0, at(14, morning, evening));
    }

    @Test
    public void takenDosesDoNotCount() {
        assertEquals(0, at(9, med("480", 1)));
        // Morning dose taken, evening one left: counted in the evening only.
        Medication twice = med("480,1200", 1);
        assertEquals(0, at(10, twice));
        assertEquals(1, at(20, twice));
    }

    @Test
    public void notScheduledToday_orNothing_countsZero() {
        Medication later = med("480", 0);
        later.setStartDate("2026-12-10");
        assertEquals(0, at(9, later));
        assertEquals(0, PendingDoses.countNow(Collections.emptyList(), LocalDateTime.of(TODAY, LocalTime.NOON)));
        assertEquals(0, PendingDoses.countNow(null, LocalDateTime.of(TODAY, LocalTime.NOON)));
    }

    @Test
    public void skippedToday_doesNotCount_butAnOldSkipDoes() {
        Medication skipped = med("480", 0);
        skipped.setDbStatus("SKIPPED");
        skipped.setLastActionDate(DateKeys.day(TODAY));
        assertEquals(0, at(9, skipped));
        skipped.setLastActionDate(DateKeys.day(TODAY.minusDays(1)));
        assertEquals(1, at(9, skipped));
    }
}
