package com.vitalflow.app.ui.vitals;

import androidx.annotation.IdRes;

import com.vitalflow.app.R;

/** The chart's time range: the last 7, 30 or 90 days, or everything. */
enum VitalRange {
    WEEK(7, R.id.range1W),
    MONTH(30, R.id.range1M),
    THREE_MONTHS(90, R.id.range3M),
    ALL(0, R.id.rangeAll);

    private static final long DAY = 24L * 60 * 60 * 1000;

    final int days;
    @IdRes final int button;

    VitalRange(int days, @IdRes int button) {
        this.days = days;
        this.button = button;
    }

    /** Readings at or after this time are in the range (0 for All). */
    long since(long now) {
        return days == 0 ? 0L : now - days * DAY;
    }

    /** The shortest range that includes a reading taken at {@code time}. */
    static VitalRange toShow(long time, long now) {
        for (VitalRange r : values()) if (r != ALL && time >= r.since(now)) return r;
        return ALL;
    }

    static VitalRange ofButton(@IdRes int id) {
        for (VitalRange r : values()) if (r.button == id) return r;
        return WEEK;
    }
}
