package com.vitalflow.app.ui.home;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.DailyHealth;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Home's hydration trend: the last 7 days, each against its own day's goal. Today counts towards
 * "goal reached" and the average only once it is reached (it is still going otherwise).
 */
public record WaterWeek(List<Day> days, int reached, int counted, int average) {

    /** One day: what was drunk, that day's goal, and how much of it (a percentage, may pass 100). */
    public record Day(LocalDate date, int ml, int goalMl, boolean logged, boolean today) {
        public int percent() {
            return goalMl > 0 ? Math.round(ml * 100f / goalMl) : 0;
        }

        public boolean reached() {
            return goalMl > 0 && ml >= goalMl;
        }
    }

    /** @param currentGoal the goal for days without a row */
    public static WaterWeek of(@Nullable List<DailyHealth> rows, LocalDate today, int currentGoal) {
        Map<String, DailyHealth> byDate = new HashMap<>();
        if (rows != null) for (DailyHealth d : rows) if (d.getDate() != null) byDate.put(d.getDate(), d);
        List<Day> days = new ArrayList<>(7);
        int reached = 0, counted = 0;
        long total = 0;
        int withWater = 0;
        for (int i = 6; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            DailyHealth row = byDate.get(date.toString());
            int ml = row != null ? Math.max(0, row.getWaterIntakeMl()) : 0;
            int goal = row != null && row.getWaterGoalMl() > 0 ? row.getWaterGoalMl() : currentGoal;
            Day day = new Day(date, ml, goal, ml > 0, i == 0);
            days.add(day);
            if (day.today() && !day.reached()) continue;
            counted++;
            if (day.reached()) reached++;
            if (ml > 0) {
                total += ml;
                withWater++;
            }
        }
        return new WaterWeek(days, reached, counted, withWater == 0 ? 0 : Math.round((float) total / withWater));
    }
}
