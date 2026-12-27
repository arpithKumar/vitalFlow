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
            out.append(String.format(Locale.US, "Yesterday: water %d/%d ml, steps %d",
                    yesterday.getWaterIntakeMl(), yesterday.getWaterGoalMl(), yesterday.getStepCount()));
            String sleep = yesterday.getSleepDuration();
            if (sleep != null && !sleep.isEmpty()) out.append(", sleep ").append(sleep);
            if (yesterday.getMoodRating() > 0) out.append(String.format(Locale.US, ", mood %d/5", yesterday.getMoodRating()));
            out.append('.');
        }
        out.append(String.format(Locale.US, " Average of the last %d %s: water %d ml, steps %d.",
                days, days == 1 ? "day" : "days", water / days, steps / days));
        return out.toString();
    }
}
