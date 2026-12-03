package com.vitalflow.app.ui.home;

import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;

/** The daily streak: earned once a day by reaching the water goal; broken by a day without it. */
final class Streak {

    /** {@link #earned} result when today's streak was already counted. */
    static final int ALREADY_TODAY = -1;

    private Streak() {
    }

    /** The streak to show: the saved count while it is current (earned today or yesterday), else 0. */
    static int shown(String lastDate, int count, LocalDate today) {
        if (lastDate == null || lastDate.isEmpty()) return count;
        boolean current = lastDate.equals(DateKeys.day(today)) || lastDate.equals(DateKeys.day(today.minusDays(1)));
        return current ? count : 0;
    }

    /** The new count after earning today's streak, or {@link #ALREADY_TODAY}. */
    static int earned(String lastDate, int count, LocalDate today) {
        if (DateKeys.day(today).equals(lastDate)) return ALREADY_TODAY;
        return DateKeys.day(today.minusDays(1)).equals(lastDate) ? count + 1 : 1;
    }

    static boolean isMilestone(int days) {
        return days == 7 || days == 30 || days == 100;
    }
}
