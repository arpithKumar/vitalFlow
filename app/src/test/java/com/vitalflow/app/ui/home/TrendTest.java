package com.vitalflow.app.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Locale;

public class TrendTest {

    // --- Sleep as stored ("7h 10m") ---

    @Test
    public void sleepMinutes_readsTheStoredText() {
        assertEquals(430, Trend.sleepMinutes("7h 10m"));
        assertEquals(0, Trend.sleepMinutes("0h 0m"));
        assertEquals(45, Trend.sleepMinutes("0h 45m"));
    }

    @Test
    public void sleepMinutes_isMinusOneForAnythingElse() {
        assertEquals(-1, Trend.sleepMinutes(null));
        assertEquals(-1, Trend.sleepMinutes(""));
        assertEquals(-1, Trend.sleepMinutes("about 7 hours"));
    }

    // --- Steps: percent against yesterday ---

    @Test
    public void steps_percentAgainstYesterday_roundedAndSigned() {
        Trend up = Trend.steps(6420, 5940);
        assertTrue(up.up);
        assertEquals("8%", up.label);
        Trend down = Trend.steps(3000, 4000);
        assertFalse(down.up);
        assertEquals("25%", down.label);
    }

    @Test
    public void steps_noTrendWithoutYesterday() {
        assertNull(Trend.steps(5000, 0));
    }

    @Test
    public void steps_sameAsYesterdayCountsAsUp() {
        Trend same = Trend.steps(4000, 4000);
        assertTrue(same.up);
        assertEquals("0%", same.label);
    }

    // --- Sleep: difference in time against the night before ---

    @Test
    public void sleep_differenceInMinutesOrHours() {
        Trend more = Trend.sleep("7h 10m", "6h 58m");
        assertTrue(more.up);
        assertEquals("12m", more.label);
        Trend less = Trend.sleep("6h 0m", "7h 25m");
        assertFalse(less.up);
        assertEquals("1h 25m", less.label);
        assertEquals("2h", Trend.sleep("8h 0m", "6h 0m").label);
    }

    @Test
    public void sleep_noTrendWhenEitherNightIsMissing() {
        assertNull(Trend.sleep("7h 10m", "0h 0m"));
        assertNull(Trend.sleep("0h 0m", "7h 10m"));
        assertNull(Trend.sleep("7h 10m", null));
    }

    // --- How full a goal ring is ---

    @Test
    public void fraction_isClampedBetweenEmptyAndFull() {
        assertEquals(0.5f, Trend.fraction(5000, 10000), 0.0001f);
        assertEquals(1f, Trend.fraction(12000, 10000), 0.0001f);
        assertEquals(0f, Trend.fraction(5, 0), 0.0001f);
        assertEquals(0f, Trend.fraction(-3, 10), 0.0001f);
    }

    // --- Day initials under the weekly bars ---

    @Test
    public void weekInitials_endOnToday() {
        // 6 Dec 2026 is a Sunday: the bars run Monday to Sunday.
        assertEquals("M,T,W,T,F,S,S",
                String.join(",", Week.initials(LocalDate.of(2026, 12, 6), Locale.US)));
        assertEquals("T,F,S,S,M,T,W",
                String.join(",", Week.initials(LocalDate.of(2026, 12, 9), Locale.US)));
    }
}
