package com.vitalflow.app.utils;

import androidx.annotation.Nullable;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Every date and time the app stores or compares, in one fixed format: ISO calendar, Western digits,
 * English day names and AM/PM. The phone's language must never change a stored value; screens format
 * what they show separately, in the phone's language.
 */
public final class DateKeys {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private static final DateTimeFormatter DOSE_TIME = DateTimeFormatter.ofPattern("hh:mm a", Locale.US);
    private static final Pattern DOSE = Pattern.compile("\\s*(\\d{1,2}):(\\d{2})\\s*([AaPp])\\.?\\s*[Mm]\\.?\\s*");
    private static final Pattern DOSE_24H = Pattern.compile("\\s*(\\d{1,2}):(\\d{2})\\s*");

    private DateKeys() {
    }

    /** "2026-12-01": the key for a day (daily stats, cycle logs, food logs, "taken today"). */
    public static String day(LocalDate date) {
        return date.toString(); // ISO-8601, independent of the default locale
    }

    public static String today() {
        return day(LocalDate.now());
    }

    @Nullable
    public static LocalDate parseDay(@Nullable String key) {
        if (key == null) return null;
        try {
            return LocalDate.parse(key);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** "Mon" … "Sun": how a medication's chosen days are stored. */
    public static String weekday(LocalDate date) {
        return weekday(date.getDayOfWeek());
    }

    public static String weekday(DayOfWeek day) {
        return day.getDisplayName(TextStyle.SHORT, Locale.US);
    }

    /** "2026-12-01 08:45:00": when a vital was measured. */
    public static String timestamp(LocalDateTime time) {
        return TIMESTAMP.format(time);
    }

    @Nullable
    public static LocalDateTime parseTimestamp(@Nullable String stored) {
        if (stored == null) return null;
        try {
            return LocalDateTime.parse(stored, TIMESTAMP);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** "19:05": the time a meal was logged. */
    public static String clock(LocalTime time) {
        return CLOCK.format(time);
    }

    /** "2026-12": a month, for monthly summaries. */
    public static String month(YearMonth month) {
        return month.toString();
    }

    /** "08:05 PM": a medication's dose time. */
    public static String doseTime(LocalTime time) {
        return DOSE_TIME.format(time);
    }

    /**
     * Reads a dose time as any version stored it ("08:05 PM", "8:05 pm", local digits, or 24-hour "20:05"
     * from a spreadsheet); null if it is not one.
     */
    @Nullable
    public static LocalTime parseDoseTime(@Nullable String stored) {
        if (stored == null) return null;
        String ascii = asciiDigits(stored);
        Matcher h24 = DOSE_24H.matcher(ascii);
        if (h24.matches()) {
            int hour = Integer.parseInt(h24.group(1));
            int minute = Integer.parseInt(h24.group(2));
            return hour <= 23 && minute <= 59 ? LocalTime.of(hour, minute) : null;
        }
        Matcher m = DOSE.matcher(ascii);
        if (!m.matches()) return null;
        int hour = Integer.parseInt(m.group(1));
        int minute = Integer.parseInt(m.group(2));
        if (hour < 1 || hour > 12 || minute > 59) return null;
        boolean pm = Character.toUpperCase(m.group(3).charAt(0)) == 'P';
        return LocalTime.of(hour % 12 + (pm ? 12 : 0), minute);
    }

    /** Replaces digits of any script (Thai, Arabic-Indic, Persian, Devanagari …) with 0-9. */
    public static String asciiDigits(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int digit = Character.isDigit(c) ? Character.digit(c, 10) : -1;
            out.append(digit >= 0 ? (char) ('0' + digit) : c);
        }
        return out.toString();
    }
}
