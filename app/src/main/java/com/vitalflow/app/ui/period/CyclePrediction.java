package com.vitalflow.app.ui.period;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Everything the Cycle screen shows, worked out from the period logs on calendar dates (no time
 * zones, so a date is the same day everywhere). Built off the main thread and never changed
 * afterwards, so the screen can read it safely.
 *
 * <p>Predictions are estimates from past cycles: the next period starts one average cycle after
 * the last one, ovulation is 14 days before that, and the fertile window is the 5 days before
 * ovulation plus ovulation day.
 */
public final class CyclePrediction {

    /** A new cycle starts when flow days are more than this many days apart. */
    static final int GAP_DAYS = 10;
    public static final int DEFAULT_LENGTH = 28;
    /** Days counted as the period when only its first day is logged. */
    static final int DEFAULT_PERIOD_DAYS = 5;
    static final int PREDICTED_DAYS = 5;
    /** How far the phase colours reach past the last period start. */
    static final int PHASE_HORIZON_DAYS = 60;

    enum Phase { MENSTRUAL, FOLLICULAR, FERTILE, OVULATION, LUTEAL, LATE }

    /**
     * One period and the cycle it starts: first and last day of bleeding, days of bleeding, and
     * days since the previous period started (0 for the first one logged).
     */
    public record Cycle(LocalDate start, LocalDate end, int durationDays, int lengthDays) {
    }

    record SymptomCount(String name, int count) {
    }

    final LocalDate today;
    /** Every log by its date key. */
    final Map<String, PeriodLog> logsByDate;
    /** Newest first. */
    final List<Cycle> cycles;
    final int averageLength;
    /** Whether {@link #averageLength} comes from the user's own cycles (else it is the 28-day default). */
    final boolean ownAverage;
    @Nullable final LocalDate lastStart;
    @Nullable final LocalDate nextStart;
    @Nullable final LocalDate ovulation;
    final Set<LocalDate> fertile;
    final Set<LocalDate> predicted;
    /** Today's day of the cycle (1 = the day the last period started), or null without a period logged. */
    @Nullable final Integer cycleDay;

    private CyclePrediction(LocalDate today, Map<String, PeriodLog> logsByDate,
                            List<Cycle> cycles) {
        this.today = today;
        this.logsByDate = Collections.unmodifiableMap(logsByDate);
        this.cycles = Collections.unmodifiableList(cycles);
        this.averageLength = averageLength(cycles);
        this.ownAverage = plausibleLengths(cycles) > 0;
        Set<LocalDate> fertileDays = new HashSet<>();
        Set<LocalDate> predictedDays = new HashSet<>();
        if (cycles.isEmpty()) {
            lastStart = null;
            nextStart = null;
            ovulation = null;
            cycleDay = null;
        } else {
            lastStart = cycles.get(0).start();
            nextStart = lastStart.plusDays(averageLength);
            ovulation = nextStart.minusDays(14);
            for (int i = 5; i >= 0; i--) fertileDays.add(ovulation.minusDays(i));
            for (int i = 0; i < PREDICTED_DAYS; i++) predictedDays.add(nextStart.plusDays(i));
            cycleDay = (int) ChronoUnit.DAYS.between(lastStart, today) + 1;
        }
        this.fertile = Collections.unmodifiableSet(fertileDays);
        this.predicted = Collections.unmodifiableSet(predictedDays);
    }

    /**
     * Today's cycle at a glance, as the Cycle screen predicts it (for widgets): the day of the cycle,
     * when the next period is expected and in how many days (negative when late). All null with no
     * period logged.
     */
    public record Glance(@Nullable Integer day, @Nullable LocalDate next, @Nullable Long daysUntilNext) {
    }

    public static Glance glance(@Nullable List<PeriodLog> logs, LocalDate today) {
        CyclePrediction p = of(logs, today);
        Long until = p.nextStart != null ? ChronoUnit.DAYS.between(today, p.nextStart) : null;
        return new Glance(p.cycleDay, p.nextStart, until);
    }

    static CyclePrediction of(@Nullable List<PeriodLog> logs, LocalDate today) {
        Map<String, PeriodLog> byDate = new HashMap<>();
        if (logs != null) {
            for (PeriodLog log : logs) byDate.put(log.date, log);
        }
        return new CyclePrediction(today, byDate, cycles(logs));
    }

    /** Periods found in the logs (flow days grouped while gaps are at most {@link #GAP_DAYS}), newest first. */
    public static List<Cycle> cycles(@Nullable List<PeriodLog> logs) {
        List<LocalDate> days = new ArrayList<>();
        if (logs != null) {
            for (PeriodLog log : logs) {
                LocalDate day = log.isFlow ? DateKeys.parseDay(log.date) : null;
                if (day != null) days.add(day);
            }
        }
        Collections.sort(days);
        List<List<LocalDate>> periods = new ArrayList<>();
        for (LocalDate day : days) {
            List<LocalDate> current = periods.isEmpty() ? null : periods.get(periods.size() - 1);
            if (current == null || ChronoUnit.DAYS.between(current.get(current.size() - 1), day) > GAP_DAYS) {
                current = new ArrayList<>();
                periods.add(current);
            }
            current.add(day);
        }
        List<Cycle> cycles = new ArrayList<>();
        for (int i = periods.size() - 1; i >= 0; i--) {
            List<LocalDate> p = periods.get(i);
            LocalDate start = p.get(0);
            LocalDate end = p.get(p.size() - 1);
            int length = i > 0 ? (int) ChronoUnit.DAYS.between(periods.get(i - 1).get(0), start) : 0;
            cycles.add(new Cycle(start, end, (int) ChronoUnit.DAYS.between(start, end) + 1, length));
        }
        return cycles;
    }

    /** A cycle length a person can have (21–44 days); longer gaps usually mean a period went unlogged. */
    public static boolean isPlausibleLength(int days) {
        return days > 20 && days < 45;
    }

    /** Average of plausible cycle lengths (21–44 days); 28 with fewer than two cycles or none plausible. */
    static int averageLength(List<Cycle> cycles) {
        long total = 0;
        for (Cycle c : cycles) {
            if (isPlausible(c)) total += c.lengthDays();
        }
        int count = plausibleLengths(cycles);
        return count == 0 ? DEFAULT_LENGTH : (int) (total / count);
    }

    /** How many cycle lengths count towards the average (none with fewer than two cycles). */
    private static int plausibleLengths(List<Cycle> cycles) {
        if (cycles.size() < 2) return 0;
        int count = 0;
        for (Cycle c : cycles) {
            if (isPlausible(c)) count++;
        }
        return count;
    }

    private static boolean isPlausible(Cycle c) {
        return isPlausibleLength(c.lengthDays());
    }

    /**
     * Days of bleeding in the current cycle: the last period's, or {@link #DEFAULT_PERIOD_DAYS} when
     * only its first day is logged (or none). The wheel, phases and figure all use this.
     */
    int periodDays() {
        int logged = cycles.isEmpty() ? 0 : cycles.get(0).durationDays();
        return logged > 1 ? logged : DEFAULT_PERIOD_DAYS;
    }

    /** Days until the next predicted period (0 or less when it is due or late). */
    int daysUntilNext() {
        return nextStart == null ? 0 : (int) ChronoUnit.DAYS.between(today, nextStart);
    }

    /** Days since the predicted start when it has passed without a new period logged; else 0. */
    int daysLate() {
        return Math.max(0, -daysUntilNext());
    }

    @Nullable
    Phase phaseToday() {
        return phase(today);
    }

    /** The phase of a day from the last period start until the next one (and after it, LATE); else null. */
    @Nullable
    Phase phase(LocalDate day) {
        if (lastStart == null || day.isBefore(lastStart)) return null;
        if (ChronoUnit.DAYS.between(lastStart, day) < periodDays()) return Phase.MENSTRUAL;
        if (day.equals(ovulation)) return Phase.OVULATION;
        if (fertile.contains(day)) return Phase.FERTILE;
        if (day.isBefore(ovulation.minusDays(5))) return Phase.FOLLICULAR;
        if (day.isBefore(nextStart)) return Phase.LUTEAL;
        return Phase.LATE;
    }

    /** Whether the calendar colours this day by phase (within the horizon after the last start). */
    boolean showsPhase(LocalDate day) {
        return lastStart != null && !day.isBefore(lastStart)
                && ChronoUnit.DAYS.between(lastStart, day) < PHASE_HORIZON_DAYS;
    }

    /**
     * The days of the current cycle for the wheel, from the last period start, by phase ({@code
     * FOLLICULAR} days are drawn plain). Empty without a period logged.
     */
    Phase[] wheel() {
        if (lastStart == null) return new Phase[0];
        Phase[] days = new Phase[averageLength];
        for (int i = 0; i < days.length; i++) days[i] = phase(lastStart.plusDays(i));
        return days;
    }

    /** Today's place on the {@link #wheel()} (0-based), or -1 when it is not on it (none logged, or late). */
    int wheelToday() {
        return cycleDay != null && cycleDay >= 1 && cycleDay <= averageLength ? cycleDay - 1 : -1;
    }

    /** The most logged symptoms, most frequent first. */
    static List<SymptomCount> topSymptoms(@Nullable List<PeriodLog> logs, int limit) {
        Map<String, Integer> counts = new HashMap<>();
        if (logs != null) {
            for (PeriodLog log : logs) {
                if (log.symptoms == null || log.symptoms.isEmpty() || log.symptoms.equals("None")) continue;
                for (String item : log.symptoms.split(",")) {
                    String name = item.trim();
                    if (!name.isEmpty()) counts.merge(name, 1, Integer::sum);
                }
            }
        }
        List<SymptomCount> list = new ArrayList<>();
        counts.forEach((name, count) -> list.add(new SymptomCount(name, count)));
        list.sort((a, b) -> b.count() != a.count() ? Integer.compare(b.count(), a.count()) : a.name().compareTo(b.name()));
        return list.subList(0, Math.min(limit, list.size()));
    }
}
