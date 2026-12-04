package com.vitalflow.app.ui.meds;

import androidx.annotation.Nullable;

import java.time.LocalDate;

/** Checks on what was typed in the add / edit medication sheet. */
final class MedInput {

    /** Used when the quantity is left empty. */
    static final int DEFAULT_QUANTITY = 30;

    private MedInput() {
    }

    /** The quantity typed: empty means {@link #DEFAULT_QUANTITY}; null when it is not a whole number from 0. */
    @Nullable
    static Integer quantity(String text) {
        String t = text.trim();
        if (t.isEmpty()) return DEFAULT_QUANTITY;
        if (!t.matches("\\d{1,9}")) return null;
        return Integer.parseInt(t);
    }

    /** No end date, or one on or after the start. */
    static boolean datesInOrder(LocalDate start, @Nullable LocalDate end) {
        return end == null || !end.isBefore(start);
    }
}
