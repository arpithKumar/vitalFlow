package com.vitalflow.app.ui.story;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.DailyHealth;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;

/** A month's water and steps for the recap: totals, and per-day averages over the days with a value. */
record RecapFigures(int waterMl, int waterDays, int steps, int stepDays) {

    static RecapFigures of(@Nullable List<DailyHealth> days) {
        int water = 0, waterDays = 0, steps = 0, stepDays = 0;
        if (days != null) {
            for (DailyHealth d : days) {
                if (d.getWaterIntakeMl() > 0) {
                    water += d.getWaterIntakeMl();
                    waterDays++;
                }
                if (d.getStepCount() > 0) {
                    steps += d.getStepCount();
                    stepDays++;
                }
            }
        }
        return new RecapFigures(water, waterDays, steps, stepDays);
    }

    boolean hasData() {
        return waterDays > 0 || stepDays > 0;
    }

    int waterPerDayMl() {
        return waterDays == 0 ? 0 : waterMl / waterDays;
    }

    int stepsPerDay() {
        return stepDays == 0 ? 0 : steps / stepDays;
    }

    /** 1900 → "1.9", 58000 → "58" (in the phone's number style). */
    static String litres(int ml, Locale locale) {
        return new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(locale)).format(ml / 1000.0);
    }
}
