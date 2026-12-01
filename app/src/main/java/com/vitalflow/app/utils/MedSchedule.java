package com.vitalflow.app.utils;

import com.vitalflow.app.data.entity.Medication;

import java.time.LocalDate;

/** Whether a medication is due on a given day: within its start and end dates, and on one of its days. */
public final class MedSchedule {

    /** Stored as the end date of a medication without one. */
    public static final String NO_END = "Forever";
    /** Stored as the days of a medication taken every day. */
    public static final String EVERY_DAY = "Everyday";

    private MedSchedule() {
    }

    public static boolean isScheduledOn(Medication med, LocalDate day) {
        // A date that cannot be read is ignored rather than hiding the medication.
        LocalDate start = DateKeys.parseDay(med.getStartDate());
        if (start != null && day.isBefore(start)) return false;
        LocalDate end = DateKeys.parseDay(med.getEndDate());
        if (end != null && day.isAfter(end)) return false;

        String days = med.getSelectedDays();
        if (days == null || days.isEmpty() || EVERY_DAY.equals(days)) return true;
        String today = DateKeys.weekday(day);
        for (String d : days.split(",")) {
            if (d.trim().equals(today)) return true;
        }
        return false;
    }
}
