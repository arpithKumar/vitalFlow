package com.vitalflow.app.utils;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.Medication;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** Whether a medication is due on a given day: within its start and end dates, and on one of its days (or its repeat rule). */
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

        Recurrence rule = Recurrence.parse(med.getRepeatRule());
        if (rule != null) return rule.isDue(day, start, med.getSelectedDays());

        String days = med.getSelectedDays();
        if (days == null || days.isEmpty() || EVERY_DAY.equals(days)) return true;
        String today = DateKeys.weekday(day);
        for (String d : days.split(",")) {
            if (d.trim().equals(today)) return true;
        }
        return false;
    }

    /** Its end date has passed. */
    public static boolean isEnded(Medication med, LocalDate day) {
        LocalDate end = DateKeys.parseDay(med.getEndDate());
        return end != null && day.isAfter(end);
    }

    /** Its start date is still ahead. */
    public static boolean isUpcoming(Medication med, LocalDate day) {
        LocalDate start = DateKeys.parseDay(med.getStartDate());
        return start != null && day.isBefore(start);
    }

    /** Ended medications, the most recently ended first. */
    public static List<Medication> ended(List<Medication> meds, LocalDate day) {
        return meds.stream()
                .filter(m -> isEnded(m, day))
                .sorted(Comparator.comparing((Medication m) -> DateKeys.parseDay(m.getEndDate())).reversed())
                .collect(Collectors.toList());
    }

    /** Medications that start later, the soonest first. */
    public static List<Medication> upcoming(List<Medication> meds, LocalDate day) {
        return meds.stream()
                .filter(m -> !isEnded(m, day) && isUpcoming(m, day))
                .sorted(Comparator.comparing((Medication m) -> DateKeys.parseDay(m.getStartDate())))
                .collect(Collectors.toList());
    }

    /**
     * Brings a medication back with new dates, keeping everything else (dose, time, days, doctor, pills
     * left). Today starts fresh: nothing taken or skipped yet.
     *
     * @param end   the new end date, or null for no end
     * @param today the current date, which the "taken today" counter is reset for
     */
    public static void restart(Medication med, LocalDate start, @Nullable LocalDate end, LocalDate today) {
        med.setStartDate(DateKeys.day(start));
        med.setEndDate(end == null ? NO_END : DateKeys.day(end));
        med.setTimesTakenToday(0);
        med.setDbStatus("PENDING");
        med.setLastActionDate(DateKeys.day(today));
    }

    /** How far ahead {@link #nextDue} looks; a monthly or every-few-weeks rule repeats well within it. */
    private static final int LOOK_AHEAD_DAYS = 400;

    /**
     * Active medications (started, not ended) that are not due on {@code day}, such as weekday, every-N
     * or monthly ones on their off days. Soonest next due date first.
     */
    public static List<Medication> notToday(List<Medication> meds, LocalDate day) {
        return meds.stream()
                .filter(m -> !isEnded(m, day) && !isUpcoming(m, day) && !isScheduledOn(m, day))
                .sorted(Comparator.comparing((Medication m) -> {
                    LocalDate next = nextDue(m, day);
                    return next == null ? LocalDate.MAX : next;
                }))
                .collect(Collectors.toList());
    }

    /** The first day after {@code day} on which the medication is due, or null if there is none. */
    @Nullable
    public static LocalDate nextDue(Medication med, LocalDate day) {
        LocalDate d = day.plusDays(1);
        for (int i = 0; i < LOOK_AHEAD_DAYS; i++, d = d.plusDays(1)) {
            if (isScheduledOn(med, d)) return d;
        }
        return null;
    }

    /** The medications with a dose in this part of the day ({@link DoseSchedule#MORNING} etc.), in order. */
    public static List<Medication> inPartOfDay(List<Medication> meds, String part) {
        return meds.stream()
                .filter(m -> DoseSchedule.timesOfDay(DoseSchedule.forMedication(
                        m.getDoseTimes(), m.getTime(), m.getFrequencyPerDay())).contains(part))
                .collect(Collectors.toList());
    }
}
