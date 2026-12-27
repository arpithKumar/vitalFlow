package com.vitalflow.app.ui.history;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

public class GoalHistoryTest {

    private static final LocalDate SUN_27 = LocalDate.of(2026, 12, 27);

    @Test
    public void week_isTheLastSevenDays_andStepsBackSevenAtATime() {
        HistoryPeriod week = HistoryPeriod.of(HistoryPeriod.Kind.WEEK, SUN_27, 0);
        assertEquals(LocalDate.of(2026, 12, 21), week.start());
        assertEquals(SUN_27, week.end());
        assertFalse("nothing after this week", week.hasNext());

        HistoryPeriod before = HistoryPeriod.of(HistoryPeriod.Kind.WEEK, SUN_27, -1);
        assertEquals(LocalDate.of(2026, 12, 14), before.start());
        assertEquals(LocalDate.of(2026, 12, 20), before.end());
        assertTrue(before.hasNext());

        // Whatever day today is, it is the last day shown (no empty future days).
        HistoryPeriod midweek = HistoryPeriod.of(HistoryPeriod.Kind.WEEK, LocalDate.of(2026, 12, 23), 0);
        assertEquals(LocalDate.of(2026, 12, 17), midweek.start());
        assertEquals(LocalDate.of(2026, 12, 23), midweek.end());
        assertEquals(before.start(), week.previous().start());
    }

    @Test
    public void month_isTheCalendarMonth() {
        HistoryPeriod month = HistoryPeriod.of(HistoryPeriod.Kind.MONTH, SUN_27, 0);
        assertEquals(LocalDate.of(2026, 12, 1), month.start());
        assertEquals(LocalDate.of(2026, 12, 31), month.end());
        assertEquals(LocalDate.of(2026, 11, 1),
                HistoryPeriod.of(HistoryPeriod.Kind.MONTH, SUN_27, -1).start());
        assertEquals(31, month.days().size());
    }

    @Test
    public void summary_countsOnlyDaysWithSomethingLogged_upToToday() {
        HistoryPeriod week = HistoryPeriod.of(HistoryPeriod.Kind.WEEK, SUN_27, 0);
        Map<LocalDate, Integer> steps = new HashMap<>();
        steps.put(LocalDate.of(2026, 12, 21), 4000);
        steps.put(LocalDate.of(2026, 12, 22), 11204);
        steps.put(LocalDate.of(2026, 12, 23), 9000);   // exactly the goal counts as met
        steps.put(LocalDate.of(2026, 12, 25), 9500);
        steps.put(SUN_27, 3000);                       // today, still going

        GoalHistory.Summary s = GoalHistory.summary(week, steps, 9000, SUN_27, true);
        assertEquals(7, s.points().size());
        // Today is still going and below its goal: shown, but not counted yet.
        assertEquals(4, s.daysLogged());
        assertEquals(3, s.daysMet());
        assertEquals(6, s.daysCounted());
        assertEquals(33704, s.total());
        assertEquals(8426, s.average());
        assertEquals(LocalDate.of(2026, 12, 22), s.best().date());
        assertEquals(2, s.bestStreak());

        GoalHistory.Point today = s.points().get(6);
        assertTrue(today.today());
        assertTrue(today.ongoing());
        assertTrue(today.logged());
        assertEquals(3000, today.value());
        assertFalse(today.met());
        GoalHistory.Point missing = s.points().get(3);
        assertFalse(missing.logged());
    }

    @Test
    public void today_counts_onceItsGoalIsMet() {
        HistoryPeriod week = HistoryPeriod.of(HistoryPeriod.Kind.WEEK, SUN_27, 0);
        Map<LocalDate, Integer> steps = new HashMap<>();
        steps.put(SUN_27, 9100);
        GoalHistory.Summary s = GoalHistory.summary(week, steps, 9000, SUN_27, true);
        assertEquals(1, s.daysLogged());
        assertEquals(1, s.daysMet());
        assertEquals(7, s.daysCounted());
        assertEquals(9100, s.average());
    }

    @Test
    public void aFinishedToday_countsEvenBelowItsGoal() {
        // Sleep: today's row holds last night, which is over.
        HistoryPeriod week = HistoryPeriod.of(HistoryPeriod.Kind.WEEK, SUN_27, 0);
        Map<LocalDate, Integer> sleep = new HashMap<>();
        sleep.put(SUN_27, 418);
        GoalHistory.Summary s = GoalHistory.summary(week, sleep, 450, SUN_27, false);
        assertEquals(1, s.daysLogged());
        assertEquals(7, s.daysCounted());
        assertFalse(s.points().get(6).ongoing());
    }

    @Test
    public void summary_ofAnEmptyPeriod_hasNoAverageOrBest() {
        HistoryPeriod week = HistoryPeriod.of(HistoryPeriod.Kind.WEEK, SUN_27, 0);
        GoalHistory.Summary s = GoalHistory.summary(week, new HashMap<>(), 9000, SUN_27, true);
        assertEquals(0, s.daysLogged());
        assertEquals(0, s.average());
        assertNull(s.best());
        assertEquals(0, s.bestStreak());
    }

    @Test
    public void futureDays_areNotCounted() {
        HistoryPeriod month = HistoryPeriod.of(HistoryPeriod.Kind.MONTH, SUN_27, 0);
        Map<LocalDate, Integer> steps = new HashMap<>();
        steps.put(LocalDate.of(2026, 12, 30), 12000); // a clock set wrong once
        GoalHistory.Summary s = GoalHistory.summary(month, steps, 9000, SUN_27, true);
        assertEquals(0, s.daysLogged());
        assertTrue(s.points().get(29).future());
    }

    @Test
    public void change_isAgainstThePreviousPeriodsAverage() {
        assertEquals(Integer.valueOf(8), GoalHistory.change(7180, 6650));
        assertEquals(Integer.valueOf(-50), GoalHistory.change(500, 1000));
        assertNull("nothing to compare with", GoalHistory.change(7180, 0));
        assertNull(GoalHistory.change(0, 6650));
    }
}
