package com.vitalflow.app.ui.home;

import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.utils.MedSchedule;

import java.time.LocalDate;
import java.util.List;

/** Doses taken today out of those due today (medications not due today don't count). */
final class TodaysDoses {

    final int taken;
    final int expected;

    private TodaysDoses(int taken, int expected) {
        this.taken = taken;
        this.expected = expected;
    }

    static TodaysDoses of(List<Medication> meds, LocalDate today) {
        int taken = 0, expected = 0;
        if (meds != null) {
            for (Medication m : meds) {
                if (m.getFrequencyPerDay() <= 0 || !MedSchedule.isScheduledOn(m, today)) continue;
                expected += m.getFrequencyPerDay();
                taken += Math.min(NextDose.takenOn(m, today), m.getFrequencyPerDay());
            }
        }
        return new TodaysDoses(taken, expected);
    }

    int percent() {
        return expected == 0 ? 0 : taken * 100 / expected;
    }
}
