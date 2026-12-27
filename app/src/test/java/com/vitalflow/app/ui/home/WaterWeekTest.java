package com.vitalflow.app.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.DailyHealth;

import org.junit.Test;

import java.time.LocalDate;
import java.util.List;

public class WaterWeekTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 27);

    private static DailyHealth day(LocalDate date, int ml, int goal) {
        DailyHealth d = new DailyHealth();
        d.setDate(date.toString());
        d.setWaterIntakeMl(ml);
        d.setWaterGoalMl(goal);
        return d;
    }

    @Test
    public void eachDay_isMeasuredAgainstItsOwnGoal() {
        WaterWeek w = WaterWeek.of(List.of(
                day(TODAY.minusDays(2), 2500, 2500),
                day(TODAY.minusDays(1), 1500, 3000)), TODAY, 2000);
        assertEquals(7, w.days().size());
        assertEquals(100, w.days().get(4).percent());
        assertTrue(w.days().get(4).reached());
        assertEquals(50, w.days().get(5).percent());
        assertFalse(w.days().get(5).reached());
    }

    @Test
    public void aDayWithoutARow_usesTheCurrentGoal_andIsNotLogged() {
        WaterWeek w = WaterWeek.of(List.of(), TODAY, 2000);
        WaterWeek.Day first = w.days().get(0);
        assertEquals(TODAY.minusDays(6), first.date());
        assertEquals(2000, first.goalMl());
        assertFalse(first.logged());
        assertEquals(0, w.average());
    }

    @Test
    public void reachedCount_andAverage_leaveTodayOut_whileItIsGoing() {
        WaterWeek w = WaterWeek.of(List.of(
                day(TODAY.minusDays(1), 2000, 2000),
                day(TODAY.minusDays(3), 1000, 2000),
                day(TODAY, 500, 2000)), TODAY, 2000);
        assertEquals(1, w.reached());
        assertEquals(6, w.counted());
        assertEquals(1500, w.average());
        assertTrue(w.days().get(6).today());
    }

    @Test
    public void todayCounts_onceItsGoalIsReached() {
        WaterWeek w = WaterWeek.of(List.of(day(TODAY, 2600, 2500)), TODAY, 2000);
        assertEquals(1, w.reached());
        assertEquals(7, w.counted());
        assertEquals(104, w.days().get(6).percent());
    }

    @Test
    public void rowsOutsideTheWeek_areLeftOut() {
        WaterWeek w = WaterWeek.of(List.of(day(TODAY.minusDays(7), 3000, 2000)), TODAY, 2000);
        for (WaterWeek.Day d : w.days()) assertFalse(d.logged());
        assertEquals(0, w.reached());
    }
}
