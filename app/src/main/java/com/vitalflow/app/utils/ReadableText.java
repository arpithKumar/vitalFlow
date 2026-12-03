package com.vitalflow.app.utils;

/** Picks light or dark text for a background colour, so messages stay readable in both themes. */
public final class ReadableText {

    private ReadableText() {
    }

    /** True when {@code argb} is dark enough that light (white) text reads best on it. */
    public static boolean isDark(int argb) {
        double r = channel((argb >> 16) & 0xFF);
        double g = channel((argb >> 8) & 0xFF);
        double b = channel(argb & 0xFF);
        double luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b; // WCAG relative luminance
        return luminance < 0.4;
    }

    private static double channel(int c) {
        double v = c / 255.0;
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }
}
