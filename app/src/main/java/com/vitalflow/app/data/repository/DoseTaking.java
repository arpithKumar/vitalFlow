package com.vitalflow.app.data.repository;

import com.vitalflow.app.data.entity.Medication;

/** What "taken" does to a medication: one more dose today and one pill fewer. */
public final class DoseTaking {

    private DoseTaking() {
    }

    /**
     * Records one dose taken on {@code med}. Returns false, changing nothing, when today's doses are
     * already all taken. The pill count never goes below zero.
     */
    public static boolean takeOne(Medication med) {
        int taken = med.getTimesTakenToday();
        if (taken >= med.getFrequencyPerDay()) return false;
        med.setTimesTakenToday(taken + 1);
        if (med.getPillsLeft() > 0) med.setPillsLeft(med.getPillsLeft() - 1);
        return true;
    }
}
