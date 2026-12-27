package com.vitalflow.app.ui.chatbot;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.account.FocusChoice;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The last 7 days as plain lines for "Summarise my week". Only numbers the person logged: no
 * name, no account details and no medication names; a day or value not logged is said so, so the
 * AI has nothing to fill in.
 */
final class WeekForAi {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

    private WeekForAi() {
    }

    static String text(@Nullable List<DailyHealth> logged, LocalDate today, int dosesTaken, int dosesDue,
                       FocusChoice focus) {
        String days = days(logged, today, focus);
        if (!focus.has(FocusChoice.MEDICINES)) return days;
        return days
                + (dosesDue > 0
                ? "Medication doses today: " + dosesTaken + " of " + dosesDue + " taken. Earlier days' doses are not recorded."
                : "No medication doses are due today.");
    }

    /**
     * One line per day for the last 7 days (oldest first), each ending in a new line.
     */
    static String days(@Nullable List<DailyHealth> logged, LocalDate today) {
        return days(logged, today, FocusChoice.ALL);
    }

    /**
     * Steps and sleep only when they are focus areas; water and mood always.
     */
    static String days(@Nullable List<DailyHealth> logged, LocalDate today, com.vitalflow.app.data.account.FocusChoice focus) {
        Map<String, DailyHealth> byDate = new HashMap<>();
        if (logged != null) for (DailyHealth d : logged) byDate.put(d.getDate(), d);
        StringBuilder out = new StringBuilder();
        for (int back = 6; back >= 0; back--) {
            LocalDate day = today.minusDays(back);
            out.append(day.format(DAY)).append(back == 0 ? " (today)" : "").append(": ");
            DailyHealth d = byDate.get(DateKeys.day(day));
            if (d == null) {
                out.append("nothing logged");
            } else {
                out.append("water ").append(d.getWaterIntakeMl()).append(" of ").append(d.getWaterGoalMl()).append(" ml");
                if (focus.has(FocusChoice.STEPS)) out.append(", steps ").append(d.getStepCount());
                if (focus.has(FocusChoice.SLEEP)) {
                    out.append(", sleep ").append(slept(d.getSleepDuration()) ? d.getSleepDuration() : "not logged");
                }
                out.append(", mood ").append(d.getMoodRating() > 0 ? d.getMoodRating() + " of 5" : "not logged");
            }
            out.append('\n');
        }
        return out.toString();
    }

    private static boolean slept(@Nullable String sleep) {
        return sleep != null && !sleep.isEmpty() && !"0h 0m".equals(sleep);
    }
}
