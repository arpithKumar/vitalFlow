package com.vitalflow.app.ui.history;

import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The figures of a Steps or Sleep history page for one period: a point per day against the goal,
 * the average and total of the days that have something logged (up to today), the best day, how
 * many days met the goal and the longest run of them.
 */
public final class GoalHistory {

    /** One day: its value (steps, or minutes of sleep), whether anything was logged, and whether it met the goal. */
    public record Point(LocalDate date, int value, boolean logged, boolean met, boolean today, boolean future,
                        boolean ongoing) {
    }

    /**
     * {@code daysLogged}: days with a figure that count so far (not today while it is still going
     * below its goal). A day with nothing logged is not a missed goal, so "goal met on X of Y" uses
     * this as Y.
     */
    public record Summary(List<Point> points, int daysLogged, int daysMet, long total, int average,
                          @Nullable Point best, int bestStreak) {
    }

    private GoalHistory() {
    }

    /**
     * @param values      per day; days missing or at 0 count as not logged
     * @param todayGoing  whether today is still adding up (steps); a finished today (last night's
     *                    sleep) counts like any other day
     */
    public static Summary summary(HistoryPeriod period, Map<LocalDate, Integer> values, int goal, LocalDate today,
                                  boolean todayGoing) {
        List<Point> points = new ArrayList<>();
        int logged = 0, met = 0, streak = 0, bestStreak = 0;
        long total = 0;
        Point best = null;
        for (LocalDate day : period.days()) {
            boolean future = day.isAfter(today);
            Integer v = values.get(day);
            int value = future || v == null ? 0 : Math.max(0, v);
            boolean has = value > 0;
            boolean reached = has && goal > 0 && value >= goal;
            boolean ongoing = todayGoing && day.equals(today) && !reached;
            Point p = new Point(day, value, has, reached, day.equals(today), future, ongoing);
            points.add(p);
            // Today is still going: it counts once its goal is met.
            if (future || ongoing) continue;
            if (has) {
                logged++;
                total += value;
                if (best == null || value > best.value()) best = p;
            }
            if (reached) {
                met++;
                streak++;
                bestStreak = Math.max(bestStreak, streak);
            } else {
                streak = 0;
            }
        }
        int average = logged == 0 ? 0 : Math.round((float) total / logged);
        return new Summary(points, logged, met, total, average, best, bestStreak);
    }

    /** Percent change of an average against the period before; null when either has nothing logged. */
    @Nullable
    public static Integer change(int average, int previousAverage) {
        if (average <= 0 || previousAverage <= 0) return null;
        return Math.round((average - previousAverage) * 100f / previousAverage);
    }
}
