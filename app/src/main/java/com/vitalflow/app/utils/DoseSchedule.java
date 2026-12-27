package com.vitalflow.app.utils;

import androidx.annotation.Nullable;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * A medication's dose times for one day, stored as minutes after midnight ("480,1200" = 08:00 and
 * 20:00), always in the order of the day and without duplicates.
 */
public final class DoseSchedule {

    private static final int DAY = 24 * 60;
    /** Suggested doses are spread over this many minutes after the first one. */
    private static final int SPREAD = 12 * 60;
    /** A suggested dose is not put closer than this to one the user already has. */
    private static final int MIN_GAP = 30;
    private static final int DEFAULT_FIRST = 8 * 60;

    private DoseSchedule() {
    }

    public static List<Integer> parse(@Nullable String stored) {
        TreeSet<Integer> minutes = new TreeSet<>();
        if (stored == null) return new ArrayList<>();
        for (String part : stored.split(",")) {
            try {
                int m = Integer.parseInt(part.trim());
                if (m >= 0 && m < DAY) minutes.add(m);
            } catch (NumberFormatException ignored) {
                // Not a dose time; skip it.
            }
        }
        return new ArrayList<>(minutes);
    }

    public static String format(List<Integer> minutes) {
        StringBuilder out = new StringBuilder();
        for (int m : new TreeSet<>(minutes)) {
            if (out.length() > 0) out.append(',');
            out.append(m);
        }
        return out.toString();
    }

    /** {@code count} doses from {@code first}, evenly spread over the next 12 hours. */
    public static List<Integer> suggest(int first, int count) {
        TreeSet<Integer> doses = new TreeSet<>();
        int n = Math.max(1, count);
        for (int i = 0; i < n; i++) {
            int offset = n == 1 ? 0 : Math.round((float) SPREAD * i / (n - 1));
            doses.add(Math.floorMod(first + offset, DAY));
        }
        return new ArrayList<>(doses);
    }

    /**
     * Changes the number of doses. Fewer: the earliest ones are kept. More: the user's times are kept
     * and suggested ones added, never on top of an existing dose.
     */
    public static List<Integer> resize(List<Integer> current, int count) {
        int n = Math.max(1, count);
        List<Integer> sorted = new ArrayList<>(new TreeSet<>(current));
        if (sorted.isEmpty()) return suggest(DEFAULT_FIRST, n);
        if (sorted.size() >= n) return new ArrayList<>(sorted.subList(0, n));

        TreeSet<Integer> doses = new TreeSet<>(sorted);
        for (int candidate : suggest(sorted.get(0), n)) {
            if (doses.size() >= n) break;
            if (farFromAll(candidate, doses)) doses.add(candidate);
        }
        // Still short (crowded schedule): an hour after the last dose, then the next free minute.
        int next = doses.last();
        while (doses.size() < n) {
            next = Math.floorMod(next + 60, DAY);
            while (doses.contains(next)) next = Math.floorMod(next + 1, DAY);
            doses.add(next);
        }
        return new ArrayList<>(doses);
    }

    /**
     * A medication's dose times. Records from before version 11 have none: they are built from the single
     * stored time and the doses per day. If the doses per day changed, the list is resized to match.
     */
    public static List<Integer> forMedication(@Nullable String doseTimes, @Nullable String time, int perDay) {
        int count = Math.max(1, perDay);
        List<Integer> doses = parse(doseTimes);
        if (doses.isEmpty()) return fromLegacy(time, count);
        return doses.size() == count ? doses : resize(doses, count);
    }

    /** For medications saved before dose times existed: one stored time and a count per day. */
    public static List<Integer> fromLegacy(@Nullable String time, int frequency) {
        LocalTime first = DateKeys.parseDoseTime(time);
        return suggest(first == null ? DEFAULT_FIRST : minutes(first), Math.max(1, frequency));
    }

    /** The first dose not taken yet today (doses are taken in order), or null when all are taken. */
    @Nullable
    public static Integer nextDose(List<Integer> doses, int takenToday) {
        int index = Math.max(0, takenToday);
        return index < doses.size() ? doses.get(index) : null;
    }

    /** "08:00 AM, 08:30 PM": readable, for the exported spreadsheet. */
    public static String toText(List<Integer> doses) {
        StringBuilder out = new StringBuilder();
        for (int m : new TreeSet<>(doses)) {
            if (out.length() > 0) out.append(", ");
            out.append(DateKeys.doseTime(time(m)));
        }
        return out.toString();
    }

    /** Reads {@link #toText} back; also accepts 24-hour times and ";" between them. */
    public static List<Integer> fromText(@Nullable String text) {
        TreeSet<Integer> doses = new TreeSet<>();
        if (text == null) return new ArrayList<>();
        for (String part : text.split("[,;]")) {
            LocalTime t = DateKeys.parseDoseTime(part.trim());
            if (t != null) doses.add(minutes(t));
        }
        return new ArrayList<>(doses);
    }

    public static final String MORNING = "Morning";
    public static final String AFTERNOON = "Afternoon";
    public static final String EVENING = "Evening";
    public static final String NIGHT = "Night";

    /**
     * The Meds filter a dose time belongs to: Morning 4:00–11:59, Afternoon 12:00–4:59 PM,
     * Evening 5:00–8:59 PM, Night 9:00 PM–3:59 (so a 1 AM dose is a night dose).
     */
    public static String timeOfDay(int minutes) {
        if (minutes < 4 * 60) return NIGHT;
        if (minutes < 12 * 60) return MORNING;
        if (minutes < 17 * 60) return AFTERNOON;
        return minutes < 21 * 60 ? EVENING : NIGHT;
    }

    /** The position of the first dose in this part of the day, or null if none falls in it. */
    @Nullable
    public static Integer doseIn(List<Integer> doses, String part) {
        for (int i = 0; i < doses.size(); i++) {
            if (timeOfDay(doses.get(i)).equals(part)) return i;
        }
        return null;
    }

    /** Every filter any of these doses belongs to, so a medication shows under each of its times. */
    public static java.util.Set<String> timesOfDay(List<Integer> doses) {
        java.util.Set<String> times = new java.util.LinkedHashSet<>();
        for (int m : new TreeSet<>(doses)) times.add(timeOfDay(m));
        return times;
    }

    public static int minutes(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }

    public static LocalTime time(int minutes) {
        return LocalTime.of(minutes / 60, minutes % 60);
    }

    private static boolean farFromAll(int candidate, TreeSet<Integer> doses) {
        for (int d : doses) {
            int gap = Math.abs(candidate - d);
            if (Math.min(gap, DAY - gap) < MIN_GAP) return false;
        }
        return true;
    }
}
