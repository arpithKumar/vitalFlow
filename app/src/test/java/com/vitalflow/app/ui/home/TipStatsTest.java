package com.vitalflow.app.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.DailyHealth;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class TipStatsTest {

    private static DailyHealth day(String date, int water, int steps, String sleep, int mood) {
        return new DailyHealth(date, water, 2000, steps, sleep, mood);
    }

    @Test
    public void usesYesterdayAndTheWeek_neverToday() {
        String text = TipStats.recent(Arrays.asList(
                day("2026-12-27", 0, 0, "0h 0m", 0),          // today: just started, left out
                day("2026-12-26", 1500, 6000, "7h 0m", 4),
                day("2026-12-25", 2500, 8000, "8h 0m", 0)), "2026-12-27");
        assertTrue(text, text.startsWith("Yesterday: water 1500/2000 ml, steps 6000, sleep 7h 0m, mood 4/5."));
        assertTrue(text, text.contains("Average of the last 2 days: water 2000 ml, steps 7000."));
        assertFalse(text, text.contains("water 0"));
    }

    @Test
    public void yesterdayMissing_saysSo() {
        String text = TipStats.recent(Collections.singletonList(day("2026-12-24", 2000, 5000, "", 0)), "2026-12-27");
        assertTrue(text, text.startsWith("Yesterday: nothing logged."));
    }

    @Test
    public void noEarlierDays() {
        assertEquals("No earlier days logged yet.",
                TipStats.recent(Collections.singletonList(day("2026-12-27", 500, 0, "", 0)), "2026-12-27"));
        assertEquals("No earlier days logged yet.", TipStats.recent(null, "2026-12-27"));
    }

    @Test
    public void stepsAndSleep_onlyWhenTheyAreFocusAreas() {
        String text = TipStats.recent(Collections.singletonList(day("2026-12-26", 1500, 6000, "7h 0m", 4)), "2026-12-27",
                com.vitalflow.app.data.account.FocusChoice.parse("Medicines"));
        assertEquals("Yesterday: water 1500/2000 ml, mood 4/5. Average of the last 1 day: water 1500 ml.", text);
    }
}
