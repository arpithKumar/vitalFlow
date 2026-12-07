package com.vitalflow.app.ui.home;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.DoseSchedule;
import com.vitalflow.app.utils.MedSchedule;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/** The "Up next" card: the soonest dose not taken yet today, or an overdue one. */
public final class NextDose {

    public enum Kind { NO_MEDS, NONE_TODAY, ALL_DONE, NEXT, OVERDUE }

    /** What the card shows; {@code med} and {@code time} are set for NEXT and OVERDUE only. */
    public record Result(Kind kind, @Nullable Medication med, @Nullable LocalTime time) {
    }

    private NextDose() {
    }

    public static Result of(@Nullable List<Medication> meds, LocalDateTime now) {
        if (meds == null || meds.isEmpty()) return new Result(Kind.NO_MEDS, null, null);
        LocalDate day = now.toLocalDate();
        LocalTime clock = now.toLocalTime();
        boolean anyDue = false;
        Medication next = null, overdue = null;
        LocalTime nextTime = null, overdueTime = null;
        for (Medication m : meds) {
            if (!MedSchedule.isScheduledOn(m, day)) continue;
            anyDue = true;
            int taken = takenOn(m, day);
            if (taken >= m.getFrequencyPerDay()) continue;
            Integer minutes = DoseSchedule.nextDose(
                    DoseSchedule.forMedication(m.getDoseTimes(), m.getTime(), m.getFrequencyPerDay()), taken);
            if (minutes == null) continue;
            LocalTime dose = DoseSchedule.time(minutes);
            if (!dose.isBefore(clock.withSecond(0).withNano(0))) {
                if (nextTime == null || dose.isBefore(nextTime)) {
                    next = m;
                    nextTime = dose;
                }
            } else if (overdueTime == null || dose.isBefore(overdueTime)) {
                overdue = m;
                overdueTime = dose;
            }
        }
        // A missed dose matters more than a later one, so it is shown first.
        if (overdue != null) return new Result(Kind.OVERDUE, overdue, overdueTime);
        if (next != null) return new Result(Kind.NEXT, next, nextTime);
        return new Result(anyDue ? Kind.ALL_DONE : Kind.NONE_TODAY, null, null);
    }

    /** Doses taken on {@code day}: the saved count belongs to the day it was last changed. */
    public static int takenOn(Medication m, LocalDate day) {
        return DateKeys.day(day).equals(m.getLastActionDate()) ? m.getTimesTakenToday() : 0;
    }
}
