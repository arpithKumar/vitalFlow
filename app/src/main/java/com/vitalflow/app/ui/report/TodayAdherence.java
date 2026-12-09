package com.vitalflow.app.ui.report;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.ui.home.NextDose;
import com.vitalflow.app.utils.MedSchedule;

import java.time.LocalDate;
import java.util.List;

/**
 * Today's doses taken out of those due, for the Report: only medicines due today count, a count
 * saved on another day is ignored, and extra taps never make it more than the doses due.
 */
record TodayAdherence(int taken, int expected) {

    enum Level { NONE, LOW, GOOD, GREAT }

    static TodayAdherence of(@Nullable List<Medication> meds, LocalDate today) {
        int taken = 0, expected = 0;
        if (meds != null) {
            for (Medication m : meds) {
                if (!MedSchedule.isScheduledOn(m, today)) continue;
                int due = Math.max(0, m.getFrequencyPerDay());
                expected += due;
                taken += Math.min(due, NextDose.takenOn(m, today));
            }
        }
        return new TodayAdherence(taken, expected);
    }

    int percent() {
        return expected == 0 ? 0 : taken * 100 / expected;
    }

    Level level() {
        if (expected == 0) return Level.NONE;
        int p = percent();
        return p >= 90 ? Level.GREAT : p >= 60 ? Level.GOOD : Level.LOW;
    }
}
