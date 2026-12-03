package com.vitalflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.Medication;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class MedScheduleTest {

    private static final LocalDate TUESDAY = LocalDate.of(2026, 12, 1);

    private static Medication med(String start, String end, String days) {
        Medication m = new Medication();
        m.setStartDate(start);
        m.setEndDate(end);
        m.setSelectedDays(days);
        return m;
    }

    @Test
    public void openEnded_everyday_isDue() {
        assertTrue(MedSchedule.isScheduledOn(med("2026-11-01", "Forever", "Everyday"), TUESDAY));
    }

    @Test
    public void afterTheEndDate_isNotDue() {
        assertFalse(MedSchedule.isScheduledOn(med("2026-11-01", "2026-11-30", "Everyday"), TUESDAY));
        assertTrue(MedSchedule.isScheduledOn(med("2026-11-01", "2026-12-01", "Everyday"), TUESDAY));
    }

    @Test
    public void beforeTheStartDate_isNotDue() {
        assertFalse(MedSchedule.isScheduledOn(med("2026-12-02", "Forever", "Everyday"), TUESDAY));
        assertTrue(MedSchedule.isScheduledOn(med("2026-12-01", "Forever", "Everyday"), TUESDAY));
    }

    @Test
    public void specificDays_onlyOnThoseDays() {
        assertTrue(MedSchedule.isScheduledOn(med("2026-11-01", "Forever", "Mon,Tue"), TUESDAY));
        assertFalse(MedSchedule.isScheduledOn(med("2026-11-01", "Forever", "Mon,Wed"), TUESDAY));
    }

    @Test
    public void missingOrUnreadableDates_doNotHideTheMedication() {
        assertTrue(MedSchedule.isScheduledOn(med(null, null, null), TUESDAY));
        assertTrue(MedSchedule.isScheduledOn(med("", "", "Everyday"), TUESDAY));
        assertTrue(MedSchedule.isScheduledOn(med("Dec 1, 2026", "garbage", "Everyday"), TUESDAY));
    }

    private static Medication named(String name, String start, String end) {
        Medication m = med(start, end, "Mon");
        m.setName(name);
        return m;
    }

    private static List<String> names(List<Medication> meds) {
        return meds.stream().map(Medication::getName).collect(Collectors.toList());
    }

    @Test
    public void endedAndUpcoming_ignoreTheDayOfWeek() {
        // Mon-only on a Tuesday is not due today, but it is neither ended nor upcoming.
        Medication mondays = med("2026-11-01", "Forever", "Mon");
        assertFalse(MedSchedule.isEnded(mondays, TUESDAY));
        assertFalse(MedSchedule.isUpcoming(mondays, TUESDAY));
        assertTrue(MedSchedule.isEnded(med("2026-11-01", "2026-11-30", "Everyday"), TUESDAY));
        assertTrue(MedSchedule.isUpcoming(med("2026-12-02", "Forever", "Everyday"), TUESDAY));
    }

    @Test
    public void ended_newestFirst_upcoming_soonestFirst() {
        List<Medication> meds = Arrays.asList(
                named("old", "2026-01-01", "2026-10-12"),
                named("recent", "2026-01-01", "2026-11-30"),
                named("later", "2026-12-20", "Forever"),
                named("soon", "2026-12-05", "Forever"),
                named("active", "2026-11-01", "Forever"));
        assertEquals(Arrays.asList("recent", "old"), names(MedSchedule.ended(meds, TUESDAY)));
        assertEquals(Arrays.asList("soon", "later"), names(MedSchedule.upcoming(meds, TUESDAY)));
    }

    @Test
    public void restart_setsNewDatesAndStartsTheDayFresh() {
        Medication m = med("2026-01-01", "2026-11-30", "Mon,Tue");
        m.setTimesTakenToday(2);
        m.setDbStatus("SKIPPED");
        m.setPillsLeft(12);

        MedSchedule.restart(m, TUESDAY, null, TUESDAY);

        assertEquals("2026-12-01", m.getStartDate());
        assertEquals(MedSchedule.NO_END, m.getEndDate());
        assertEquals(0, m.getTimesTakenToday());
        assertEquals("PENDING", m.getDbStatus());
        assertEquals("2026-12-01", m.getLastActionDate());
        assertEquals("Mon,Tue", m.getSelectedDays()); // everything else is kept
        assertEquals(12, m.getPillsLeft());
        assertTrue(MedSchedule.isScheduledOn(m, TUESDAY));

        MedSchedule.restart(m, TUESDAY, LocalDate.of(2026, 12, 31), TUESDAY);
        assertEquals("2026-12-31", m.getEndDate());
    }
}
