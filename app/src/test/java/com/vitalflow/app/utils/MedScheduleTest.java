package com.vitalflow.app.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.Medication;

import org.junit.Test;

import java.time.LocalDate;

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
}
