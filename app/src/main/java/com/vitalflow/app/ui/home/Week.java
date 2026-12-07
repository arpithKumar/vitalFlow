package com.vitalflow.app.ui.home;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The 7 calendar days ending today, for the weekly charts; a day without a log is 0. */
final class Week {

    private Week() {
    }

    static List<LocalDate> ending(LocalDate today) {
        List<LocalDate> days = new ArrayList<>(7);
        for (int i = 6; i >= 0; i--) days.add(today.minusDays(i));
        return days;
    }

    /** One-letter day names under the weekly bars, in the phone's language. */
    static String[] initials(LocalDate today) {
        return initials(today, Locale.getDefault());
    }

    static String[] initials(LocalDate today, Locale locale) {
        List<LocalDate> days = ending(today);
        String[] names = new String[days.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = days.get(i).getDayOfWeek().getDisplayName(TextStyle.NARROW, locale);
        }
        return names;
    }

    static float[] water(List<DailyHealth> logged, LocalDate today) {
        float[] values = new float[7];
        if (logged != null) {
            for (DailyHealth d : logged) {
                int i = index(d.getDate(), today);
                if (i >= 0) values[i] = d.getWaterIntakeMl();
            }
        }
        return values;
    }

    static float[] calories(List<FoodLog> meals, LocalDate today) {
        float[] values = new float[7];
        if (meals != null) {
            for (FoodLog f : meals) {
                int i = index(f.date, today);
                if (i >= 0) values[i] += f.calories;
            }
        }
        return values;
    }

    private static int index(String date, LocalDate today) {
        LocalDate day = DateKeys.parseDay(date);
        if (day == null) return -1;
        long back = java.time.temporal.ChronoUnit.DAYS.between(day, today);
        return back >= 0 && back < 7 ? (int) (6 - back) : -1;
    }
}
