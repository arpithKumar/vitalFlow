package com.vitalflow.app.data.repository;

import com.vitalflow.app.data.entity.Medication;

/** What taking or un-taking a dose does to a medication: today's count and the pills left. */
public final class DoseTaking {

    public enum Result {
        /** Today's doses were already all taken; nothing changed. */
        NOT_TAKEN,
        TAKEN_WITH_PILL,
        /** Counted, but no pills were left to take one from. */
        TAKEN_WITHOUT_PILL
    }

    private DoseTaking() {
    }

    /** Records one dose taken on {@code med}. The pill count never goes below zero. */
    public static Result takeOne(Medication med) {
        int taken = med.getTimesTakenToday();
        if (taken >= med.getFrequencyPerDay()) return Result.NOT_TAKEN;
        med.setTimesTakenToday(taken + 1);
        if (med.getPillsLeft() > 0) {
            med.setPillsLeft(med.getPillsLeft() - 1);
            return Result.TAKEN_WITH_PILL;
        }
        return Result.TAKEN_WITHOUT_PILL;
    }

    /** Takes back one dose; the pill goes back only if one was used for it. */
    public static void untakeOne(Medication med, boolean pillWasUsed) {
        int taken = med.getTimesTakenToday();
        if (taken <= 0) return;
        med.setTimesTakenToday(taken - 1);
        if (pillWasUsed) med.setPillsLeft(med.getPillsLeft() + 1);
    }
}
