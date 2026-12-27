package com.vitalflow.app.data.fitness;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;

/** The workout reminder: on the chosen days (ISO numbers, "1,3,5" = Mon/Wed/Fri), unless you trained. */
public final class WorkoutReminderRule {

    private WorkoutReminderRule() {
    }

    public static Set<DayOfWeek> days(String stored) {
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        if (stored == null) return days;
        for (String part : stored.split(",")) {
            try {
                int n = Integer.parseInt(part.trim());
                if (n >= 1 && n <= 7) days.add(DayOfWeek.of(n));
            } catch (NumberFormatException e) {
                // skipped
            }
        }
        return days;
    }

    public static String store(Set<DayOfWeek> days) {
        StringJoiner j = new StringJoiner(",");
        for (DayOfWeek d : EnumSet.copyOf(days.isEmpty() ? EnumSet.noneOf(DayOfWeek.class) : days)) j.add(String.valueOf(d.getValue()));
        return j.toString();
    }

    /** A workout started today (finished or still going) means no reminder. */
    public static boolean due(String stored, LocalDate today, List<Workout> workouts, ZoneId zone) {
        if (!days(stored).contains(today.getDayOfWeek())) return false;
        for (Workout w : workouts) {
            if (Instant.ofEpochMilli(w.startedAt).atZone(zone).toLocalDate().equals(today)) return false;
        }
        return true;
    }
}
