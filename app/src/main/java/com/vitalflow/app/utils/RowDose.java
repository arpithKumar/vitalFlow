package com.vitalflow.app.utils;

import androidx.annotation.Nullable;

import java.util.List;

/**
 * The dose a medication row on the Meds screen shows. Under "All" it is the first dose not taken
 * yet today (the last one once all are taken). Under a part of the day (Morning, Evening…) it is
 * that part's own dose, so an Evening row never says "Overdue · 9:00 AM".
 * Doses are counted in order: the first {@code takenToday} doses are the taken ones.
 */
public final class RowDose {

    private final int minutes;
    private final boolean overdue;

    private RowDose(int minutes, boolean overdue) {
        this.minutes = minutes;
        this.overdue = overdue;
    }

    /**
     * @param doses      today's dose times, minutes after midnight, in order (at least one)
     * @param takenToday doses taken today
     * @param part       the chosen filter ({@link DoseSchedule#MORNING} etc.), or null for All
     * @param nowMinutes the time now, minutes after midnight
     */
    public static RowDose of(List<Integer> doses, int takenToday, @Nullable String part, int nowMinutes) {
        int taken = Math.max(0, takenToday);
        Integer index = part == null ? null : DoseSchedule.doseIn(doses, part);
        if (index == null) index = Math.min(taken, doses.size() - 1);
        int time = doses.get(index);
        boolean isTaken = index < taken;
        return new RowDose(time, !isTaken && time < nowMinutes);
    }

    /** The dose's time, minutes after midnight. */
    public int minutes() {
        return minutes;
    }

    /** Its time has passed and it has not been taken. */
    public boolean overdue() {
        return overdue;
    }
}
