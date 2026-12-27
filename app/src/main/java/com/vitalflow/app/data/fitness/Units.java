package com.vitalflow.app.data.fitness;

import java.util.Locale;

/** Weights lifted are kept in kg and shown in kg or lb (Settings › Fitness; first guess from the region). */
public final class Units {

    public static final String KG = "kg";
    public static final String LB = "lb";
    private static final double LB_PER_KG = 2.2046226218;

    private Units() {
    }

    public static String forRegion(Locale locale) {
        String c = locale.getCountry();
        return "US".equals(c) || "LR".equals(c) || "MM".equals(c) ? LB : KG;
    }

    public static double show(double kg, String unit) {
        return LB.equals(unit) ? kg * LB_PER_KG : kg;
    }

    public static double toKg(double value, String unit) {
        return LB.equals(unit) ? value / LB_PER_KG : value;
    }
}
