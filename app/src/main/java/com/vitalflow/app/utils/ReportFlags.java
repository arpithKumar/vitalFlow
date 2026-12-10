package com.vitalflow.app.utils;

import androidx.annotation.Nullable;

/** Readings the health report marks for a doctor's attention: heart rate above 100, oxygen below 95. */
public final class ReportFlags {

    private ReportFlags() {
    }

    public static boolean outOfRange(@Nullable String type, @Nullable String value) {
        if (type == null || value == null) return false;
        double v;
        try {
            v = Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            return false; // not a number: not flagged
        }
        if (type.equals("Heart Rate")) return v > 100;
        if (type.contains("Oxygen")) return v < 95;
        return false;
    }
}
