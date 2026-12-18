package com.vitalflow.app.reminders;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.ui.chatbot.DosesToday;
import com.vitalflow.app.ui.period.CyclePrediction;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which health reminders are due (docs/design/lumen-v5-health-notifications.html), worked out on the
 * phone from what was logged: nothing is sent anywhere.
 */
public final class HealthNudges {

    public enum CycleKind { COMING, TODAY, LATE, FERTILE }

    /** A cycle reminder, the predicted start it is about, and a key so it is sent once. */
    public record Cycle(CycleKind kind, LocalDate expected) {
        public String key() {
            return kind + ":" + expected;
        }
    }

    static final int COMING_DAYS = 2;
    static final int LATE_DAYS = 3;
    /** The fertile window starts 5 days before ovulation, which is 14 days before the next period. */
    static final int FERTILE_DAYS_BEFORE = 19;
    /** A reading type not logged for this many days gets a check-in. */
    static final int READING_GAP_DAYS = 7;

    private HealthNudges() {
    }

    /**
     * Today's cycle reminder, or null. Needs two periods logged (one gives no real prediction).
     * Logging a period moves the prediction on, so no reminder follows one already logged.
     */
    @Nullable
    public static Cycle cycle(LocalDate today, @Nullable List<PeriodLog> logs, boolean fertileOn) {
        if (CyclePrediction.cycles(logs).size() < 2) return null;
        LocalDate next = CyclePrediction.glance(logs, today).next();
        if (next == null) return null;
        long until = ChronoUnit.DAYS.between(today, next);
        if (until == COMING_DAYS) return new Cycle(CycleKind.COMING, next);
        if (until == 0) return new Cycle(CycleKind.TODAY, next);
        if (until == -LATE_DAYS) return new Cycle(CycleKind.LATE, next);
        if (fertileOn && until == FERTILE_DAYS_BEFORE) return new Cycle(CycleKind.FERTILE, next);
        return null;
    }

    /** Today's doses not taken yet, in time order. */
    public static List<DosesToday.Dose> dosesLeft(@Nullable List<DosesToday.Dose> doses) {
        List<DosesToday.Dose> left = new ArrayList<>();
        if (doses != null) for (DosesToday.Dose d : doses) if (d.status() != DosesToday.Status.TAKEN) left.add(d);
        left.sort(Comparator.comparing(DosesToday.Dose::time));
        return left;
    }

    /**
     * The chosen reading types (stored names, "Blood Pressure") last logged a week or more ago, in
     * the order of their last reading. A type never logged gets no check-in.
     */
    public static List<String> readingsDue(@Nullable List<Vital> vitals, Set<String> chosen, LocalDate today,
                                           ZoneId zone) {
        Map<String, Long> last = new HashMap<>();
        if (vitals != null) {
            for (Vital v : vitals) {
                if (v.getType() == null || !chosen.contains(v.getType())) continue;
                last.merge(v.getType(), v.getTimestamp(), Math::max);
            }
        }
        List<String> due = new ArrayList<>();
        last.entrySet().stream().sorted(Map.Entry.comparingByValue()).forEach(e -> {
            LocalDate day = Instant.ofEpochMilli(e.getValue()).atZone(zone).toLocalDate();
            if (ChronoUnit.DAYS.between(day, today) >= READING_GAP_DAYS) due.add(e.getKey());
        });
        return due;
    }
}
