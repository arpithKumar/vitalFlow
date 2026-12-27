package com.vitalflow.app.ui.home;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/**
 * The numbers the daily AI tip is based on: yesterday and the average of the earlier days, never
 * today. The tip is made once a day and kept, so today's numbers (water 0 first thing in the
 * morning) would soon be wrong; these do not change during the day.
 */
final class TipStats {

    private TipStats() {
    }

    static String recent(@Nullable List<DailyHealth> history, String todayKey) {
        return recent(history, todayKey, com.vitalflow.app.data.account.FocusChoice.ALL);
    }

    /** Steps and sleep only when they are focus areas (water and mood always). */
    static String recent(@Nullable List<DailyHealth> history, String todayKey, com.vitalflow.app.data.account.FocusChoice focus) {
        boolean withSteps = focus.has(com.vitalflow.app.data.account.FocusChoice.STEPS);
        boolean withSleep = focus.has(com.vitalflow.app.data.account.FocusChoice.SLEEP);
        LocalDate today = DateKeys.parseDay(todayKey);
        String yesterdayKey = today == null ? "" : DateKeys.day(today.minusDays(1));
        DailyHealth yesterday = null;
        int days = 0;
        long water = 0;
        long steps = 0;
        if (history != null) {
            for (DailyHealth d : history) {
                if (d == null || d.getDate() == null || d.getDate().compareTo(todayKey) >= 0) continue;
                if (d.getDate().equals(yesterdayKey)) yesterday = d;
                days++;
                water += d.getWaterIntakeMl();
                steps += d.getStepCount();
            }
        }
        if (days == 0) return "No earlier days logged yet.";

        StringBuilder out = new StringBuilder();
        if (yesterday == null) {
            out.append("Yesterday: nothing logged.");
        } else {
            out.append(String.format(Locale.US, "Yesterday: water %d/%d ml",
                    yesterday.getWaterIntakeMl(), yesterday.getWaterGoalMl()));
            if (withSteps) out.append(String.format(Locale.US, ", steps %d", yesterday.getStepCount()));
            String sleep = yesterday.getSleepDuration();
            if (withSleep && sleep != null && !sleep.isEmpty()) out.append(", sleep ").append(sleep);
            if (yesterday.getMoodRating() > 0) out.append(String.format(Locale.US, ", mood %d/5", yesterday.getMoodRating()));
            out.append('.');
        }
        out.append(String.format(Locale.US, " Average of the last %d %s: water %d ml",
                days, days == 1 ? "day" : "days", water / days));
        if (withSteps) out.append(String.format(Locale.US, ", steps %d", steps / days));
        out.append('.');
        return out.toString();
    }
}
