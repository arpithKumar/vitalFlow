package com.vitalflow.app.utils;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.Medication;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** The number on the Meds tab: medications with a dose still to take in the current part of the day. */
public final class PendingDoses {

    private PendingDoses() {
    }

    public static int countNow(@Nullable List<Medication> meds, LocalDateTime now) {
        if (meds == null) return 0;
        LocalDate today = now.toLocalDate();
        String todayKey = DateKeys.day(today);
        String part = DoseSchedule.timeOfDay(DoseSchedule.minutes(now.toLocalTime()));
        int count = 0;
        for (Medication m : meds) {
            if (!MedSchedule.isScheduledOn(m, today)) continue;
            // Counts and status belong to the day they were last changed (see Medication.checkDailyReset).
            boolean actedToday = todayKey.equals(m.getLastActionDate());
            if (actedToday && "SKIPPED".equals(m.getDbStatus())) continue;
            int taken = actedToday ? m.getTimesTakenToday() : 0;
            List<Integer> doses = DoseSchedule.forMedication(m.getDoseTimes(), m.getTime(), m.getFrequencyPerDay());
            for (int i = Math.max(0, taken); i < doses.size(); i++) {
                if (DoseSchedule.timeOfDay(doses.get(i)).equals(part)) {
                    count++;
                    break;
                }
            }
        }
        return count;
    }
}
