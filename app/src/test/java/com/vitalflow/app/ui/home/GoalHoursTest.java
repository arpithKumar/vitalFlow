package com.vitalflow.app.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class GoalHoursTest {

    @Test
    public void readsWholeAndHalfHours_withPointOrComma() {
        assertEquals(8f, GoalHours.parse("8"), 0f);
        assertEquals(7.5f, GoalHours.parse("7.5"), 0f);
        assertEquals(7.5f, GoalHours.parse(" 7,5 "), 0f);
    }

    @Test
    public void roundsToTheNearestQuarterHour() {
        assertEquals(7.25f, GoalHours.parse("7.2"), 0f);
        assertEquals(7.75f, GoalHours.parse("7.8"), 0f);
    }

    @Test
    public void refusesOutOfRangeOrNotANumber() {
        assertNull(GoalHours.parse("2"));
        assertNull(GoalHours.parse("15"));
        assertNull(GoalHours.parse(""));
        assertNull(GoalHours.parse("eight"));
        assertNull(GoalHours.parse(null));
        assertNull(GoalHours.parse("NaN"));
    }

    @Test
    public void showsWithoutATrailingZero() {
        assertEquals("8", GoalHours.format(8f));
        assertEquals("7.5", GoalHours.format(7.5f));
        assertEquals("7.25", GoalHours.format(7.25f));
    }
}
