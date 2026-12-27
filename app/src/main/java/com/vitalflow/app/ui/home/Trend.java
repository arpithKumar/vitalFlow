package com.vitalflow.app.ui.home;

import androidx.annotation.Nullable;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A change against yesterday, as Home's glance rows show it: a direction and a short label. */
public final class Trend {

    private static final Pattern SLEEP = Pattern.compile("(\\d+)h (\\d+)m");

    /** Up (or the same) against yesterday. */
    final boolean up;
    /** The size of the change without its sign ("8%", "12m", "1h 25m"). */
    final String label;

    private Trend(boolean up, String label) {
        this.up = up;
        this.label = label;
    }

    /** Steps against yesterday in percent; none when yesterday has no steps. */
    @Nullable
    static Trend steps(int today, int yesterday) {
        if (yesterday <= 0) return null;
        long percent = Math.round((today - yesterday) * 100.0 / yesterday);
        return new Trend(percent >= 0, Math.abs(percent) + "%");
    }

    /** Last night's sleep against the night before; none when either night has no sleep. */
    @Nullable
    static Trend sleep(@Nullable String today, @Nullable String yesterday) {
        int now = sleepMinutes(today);
        int before = sleepMinutes(yesterday);
        if (now <= 0 || before <= 0) return null;
        int diff = Math.abs(now - before);
        String label = diff < 60 ? diff + "m"
                : diff % 60 == 0 ? diff / 60 + "h"
                : String.format(Locale.ROOT, "%dh %dm", diff / 60, diff % 60);
        return new Trend(now >= before, label);
    }

    /** Minutes of sleep in the stored form "7h 10m", or -1 if the text is not in that form. */
    public static int sleepMinutes(@Nullable String stored) {
        if (stored == null) return -1;
        Matcher m = SLEEP.matcher(stored.trim());
        if (!m.matches()) return -1;
        return Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
    }

    /** How full a goal ring is: value / goal, between 0 and 1. */
    static float fraction(float value, float goal) {
        if (goal <= 0 || value <= 0) return 0f;
        return Math.min(1f, value / goal);
    }
}
