package com.vitalflow.app.data.repair;

import androidx.annotation.Nullable;

import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.DoseSchedule;
import com.vitalflow.app.utils.MedSchedule;

import java.text.DateFormat;
import java.text.ParsePosition;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rewrites dates and times that older versions stored in the phone's language into the fixed formats
 * of {@link DateKeys}. Each method returns the repaired value (unchanged if it was already right), or
 * null when the value is not recognisable and should be left as it is.
 */
public final class StoredDateRepair {

    /** Thai Buddhist years are 543 ahead; no real record is dated after 2400. */
    private static final int BUDDHIST_OFFSET = 543;
    private static final int FIRST_BUDDHIST_YEAR_SEEN = 2400;
    private static final Pattern DAY = Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})");
    private static final Pattern TIMESTAMP = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})( \\d{2}:\\d{2}:\\d{2})?");
    private static final Pattern CLOCK = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d");

    private StoredDateRepair() {
    }

    @Nullable
    public static String dayKey(@Nullable String stored) {
        if (stored == null) return null;
        Matcher m = DAY.matcher(DateKeys.asciiDigits(stored.trim()));
        if (!m.matches()) return null;
        int year = Integer.parseInt(m.group(1));
        if (year >= FIRST_BUDDHIST_YEAR_SEEN) year -= BUDDHIST_OFFSET;
        try {
            return DateKeys.day(LocalDate.of(year, Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3))));
        } catch (java.time.DateTimeException e) {
            return null;
        }
    }

    /** "yyyy-MM-dd HH:mm:ss", or a bare day as the old daily heart-rate entry stored it. */
    @Nullable
    public static String timestamp(@Nullable String stored) {
        if (stored == null) return null;
        Matcher m = TIMESTAMP.matcher(DateKeys.asciiDigits(stored.trim()));
        if (!m.matches()) return null;
        String day = dayKey(m.group(1));
        if (day == null) return null;
        return m.group(2) == null ? day : day + m.group(2);
    }

    /**
     * A medication's start or end date, which older versions stored as shown on screen ("Dec 31, 2026").
     *
     * @param writtenIn the phone's language, most likely the one the date was written in
     */
    @Nullable
    public static String medDate(@Nullable String stored, Locale writtenIn) {
        if (stored == null) return null;
        String value = stored.trim();
        if (value.isEmpty() || MedSchedule.NO_END.equalsIgnoreCase(value)) return stored;
        String iso = dayKey(value);
        if (iso != null) return iso;
        for (Locale locale : new Locale[]{writtenIn, Locale.US}) {
            Date parsed = parseWhole(DateFormat.getDateInstance(DateFormat.MEDIUM, locale), value);
            if (parsed != null) {
                return DateKeys.day(parsed.toInstant().atZone(ZoneId.systemDefault()).toLocalDate());
            }
        }
        return null;
    }

    @Nullable
    public static String doseTime(@Nullable String stored) {
        LocalTime time = DateKeys.parseDoseTime(stored);
        return time == null ? null : DateKeys.doseTime(time);
    }

    @Nullable
    public static String clock(@Nullable String stored) {
        if (stored == null) return null;
        String ascii = DateKeys.asciiDigits(stored.trim());
        return CLOCK.matcher(ascii).matches() ? ascii : null;
    }

    @Nullable
    private static Date parseWhole(DateFormat format, String text) {
        format.setLenient(false);
        ParsePosition position = new ParsePosition(0);
        Date date = format.parse(text, position);
        return date != null && position.getIndex() == text.length() ? date : null;
    }

    /** A medication's dose times ("480,1200"), filled in or resized as {@link DoseSchedule#forMedication}. */
    public static String doseTimes(@Nullable String stored, @Nullable String time, int perDay) {
        return DoseSchedule.format(DoseSchedule.forMedication(stored, time, perDay));
    }
}
