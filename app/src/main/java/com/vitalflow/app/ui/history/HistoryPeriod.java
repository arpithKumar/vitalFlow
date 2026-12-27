package com.vitalflow.app.ui.history;

import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

/**
 * The days a history chart shows: a week (the last 7 days, ending today, so today is always the
 * last bar) or a calendar month, {@code offset} periods back (0 = the one holding today, -1 the one
 * before).
 */
public record HistoryPeriod(Kind kind, LocalDate start, LocalDate end, boolean hasNext) {

    public enum Kind { WEEK, MONTH }

    public static HistoryPeriod of(Kind kind, LocalDate today, int offset) {
        int back = Math.min(0, offset);
        if (kind == Kind.WEEK) {
            LocalDate end = today.plusWeeks(back);
            return new HistoryPeriod(kind, end.minusDays(6), end, back < 0);
        }
        LocalDate start = today.withDayOfMonth(1).plusMonths(back);
        return new HistoryPeriod(kind, start, start.with(TemporalAdjusters.lastDayOfMonth()), back < 0);
    }

    /** Every day of the period, first to last. */
    public List<LocalDate> days() {
        List<LocalDate> days = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) days.add(d);
        return days;
    }

    /** The period just before this one (for "vs last week"). */
    public HistoryPeriod previous() {
        LocalDate start = kind == Kind.WEEK ? this.start.minusWeeks(1) : this.start.minusMonths(1);
        LocalDate end = kind == Kind.WEEK ? start.plusDays(6) : start.with(TemporalAdjusters.lastDayOfMonth());
        return new HistoryPeriod(kind, start, end, true);
    }
}
