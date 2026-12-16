package com.vitalflow.app.ui.chatbot;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.ui.home.NextDose;
import com.vitalflow.app.utils.DoseSchedule;
import com.vitalflow.app.utils.MedSchedule;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Today's doses for the chat's "Meds due today": worked out by the app from the schedule, so the
 * answer is exact and nothing is sent to the AI.
 */
public final class DosesToday {

    public enum Status { TAKEN, OVERDUE, DUE }

    public record Dose(String name, @Nullable String dosage, LocalTime time, Status status) {
    }

    private DosesToday() {
    }

    public static List<Dose> of(@Nullable List<Medication> meds, LocalDateTime now) {
        List<Dose> doses = new ArrayList<>();
        if (meds == null) return doses;
        LocalDate day = now.toLocalDate();
        LocalTime clock = now.toLocalTime().withSecond(0).withNano(0);
        for (Medication m : meds) {
            if (m.getFrequencyPerDay() <= 0 || !MedSchedule.isScheduledOn(m, day)) continue;
            int taken = NextDose.takenOn(m, day);
            List<Integer> times = DoseSchedule.forMedication(m.getDoseTimes(), m.getTime(), m.getFrequencyPerDay());
            for (int i = 0; i < times.size(); i++) {
                LocalTime time = DoseSchedule.time(times.get(i));
                // Doses are taken in order, so the first ones in the day are the taken ones.
                Status status = i < taken ? Status.TAKEN : time.isBefore(clock) ? Status.OVERDUE : Status.DUE;
                doses.add(new Dose(m.getName(), m.getDosage(), time, status));
            }
        }
        doses.sort(Comparator.comparing(Dose::time));
        return doses;
    }
}
