package com.vitalflow.app.ui.sleep;

import androidx.annotation.Nullable;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/**
 * A night the person logs: the evening it began, when they went to bed and when they woke up. A
 * bedtime in the small hours still belongs to that night. The night is kept on the morning they
 * woke up, like Health Connect's sleep and Home's Sleep row.
 */
public final class SleepNight {

    /** Shorter or longer than this asks "Is that right?" before saving. */
    static final int SHORTEST_MINUTES = 30, LONGEST_MINUTES = 16 * 60;
    /** Before this hour, a bedtime is after midnight (the next calendar day). */
    private static final int SMALL_HOURS_END = 12;
    private static final DateTimeFormatter STORED = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private final LocalDateTime bed;
    private final LocalDateTime wake;

    public SleepNight(LocalDate evening, LocalTime bedtime, LocalTime wakeUp) {
        bed = bedtime.getHour() < SMALL_HOURS_END ? evening.plusDays(1).atTime(bedtime) : evening.atTime(bedtime);
        LocalDateTime w = bed.toLocalDate().atTime(wakeUp);
        if (!w.isAfter(bed)) w = w.plusDays(1);
        // Same time means nothing slept, not a whole day.
        wake = wakeUp.equals(bedtime) ? bed : w;
    }

    public int minutes() {
        return (int) Duration.between(bed, wake).toMinutes();
    }

    /** The day the night is kept on: the morning they woke up. */
    public LocalDate morning() {
        return wake.toLocalDate();
    }

    public boolean unusual() {
        return minutes() < SHORTEST_MINUTES || minutes() > LONGEST_MINUTES;
    }

    /** "7h 20m", as the day row keeps sleep. */
    public String stored() {
        return format(minutes());
    }

    public String storedStart() {
        return bed.toLocalTime().format(STORED);
    }

    public String storedEnd() {
        return wake.toLocalTime().format(STORED);
    }

    public static String format(int minutes) {
        return String.format(Locale.ROOT, "%dh %dm", minutes / 60, minutes % 60);
    }

    /** A stored bedtime or wake-up time, or null when empty or not a time. */
    @Nullable
    public static LocalTime time(@Nullable String stored) {
        if (stored == null || stored.isEmpty()) return null;
        try {
            return LocalTime.parse(stored, STORED);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
