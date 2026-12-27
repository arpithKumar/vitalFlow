package com.vitalflow.app.backup;

import androidx.annotation.Nullable;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;

/** When automatic backups run: how often, and around what time of day. */
public final class BackupSchedule {

    public static final LocalTime DEFAULT_TIME = LocalTime.of(2, 0);

    public enum Frequency {
        // "saved" values are what older versions stored in vital_prefs/sync_frequency.
        OFF("Manual (Off)", 0), DAILY("Daily", 1), WEEKLY("Weekly", 7), MONTHLY("Monthly", 30);

        public final String saved;
        public final int days;

        Frequency(String saved, int days) {
            this.saved = saved;
            this.days = days;
        }

        public boolean isOn() {
            return days > 0;
        }

        public static Frequency fromSaved(@Nullable String saved) {
            for (Frequency f : values()) if (f.saved.equals(saved)) return f;
            return OFF;
        }
    }

    private BackupSchedule() {
    }

    /** Time until the next {@code at} after {@code now}; a whole day when it is exactly now. */
    public static Duration untilNext(LocalDateTime now, LocalTime at) {
        LocalDateTime next = now.toLocalDate().atTime(at);
        if (!next.isAfter(now)) next = next.plusDays(1);
        return Duration.between(now, next);
    }

    /**
     * When the next automatic backup is due: the chosen time of day, so a late run never shifts the
     * schedule. Weekly and monthly backups count from the last backup (one made by hand counts too).
     */
    public static LocalDateTime nextRun(LocalDateTime now, LocalTime at, Frequency frequency,
                                        @Nullable LocalDateTime lastBackup) {
        LocalDateTime next = now.plus(untilNext(now, at));
        if (lastBackup != null && frequency.days > 1) {
            LocalDateTime due = lastBackup.toLocalDate().plusDays(frequency.days).atTime(at);
            if (due.isAfter(next)) next = due;
        }
        return next;
    }

    /** A saved "HH:mm" time, or 2:00 AM. */
    public static LocalTime parseTime(@Nullable String saved) {
        if (saved == null) return DEFAULT_TIME;
        try {
            return LocalTime.parse(saved);
        } catch (DateTimeParseException e) {
            return DEFAULT_TIME;
        }
    }
}
