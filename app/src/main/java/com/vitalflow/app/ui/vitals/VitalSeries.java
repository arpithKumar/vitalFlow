package com.vitalflow.app.ui.vitals;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.Vital;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The readings of one type since a time, oldest first, for the trend chart and its average,
 * minimum and maximum. Blood pressure charts the systolic value; unreadable values are skipped.
 */
final class VitalSeries {

    record Point(long time, float value, Vital source) {
    }

    private final List<Point> points;

    private VitalSeries(List<Point> points) {
        this.points = points;
    }

    static VitalSeries of(@Nullable List<Vital> vitals, VitalType type, long since) {
        List<Point> points = new ArrayList<>();
        if (vitals != null) {
            for (Vital v : vitals) {
                if (!type.stored.equals(v.getType()) || v.getTimestamp() < since) continue;
                try {
                    points.add(new Point(v.getTimestamp(), Float.parseFloat(v.getValue1()), v));
                } catch (NumberFormatException | NullPointerException e) {
                    // Not a number: left out of the chart.
                }
            }
        }
        points.sort(Comparator.comparingLong(Point::time));
        return new VitalSeries(points);
    }

    List<Point> points() {
        return points;
    }

    /** One day of readings: its average, lowest and highest value, and how many. */
    record Day(LocalDate date, long time, float average, float min, float max, int count, List<Vital> sources) {
    }

    /** The readings by day, oldest first; each day is placed at its midday. */
    List<Day> days(ZoneId zone) {
        List<Day> days = new ArrayList<>();
        int i = 0;
        while (i < points.size()) {
            LocalDate date = dayOf(points.get(i), zone);
            float sum = 0, min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
            List<Vital> sources = new ArrayList<>();
            int start = i;
            while (i < points.size() && dayOf(points.get(i), zone).equals(date)) {
                float v = points.get(i).value();
                sum += v;
                min = Math.min(min, v);
                max = Math.max(max, v);
                sources.add(points.get(i).source());
                i++;
            }
            int count = i - start;
            long noon = date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli();
            days.add(new Day(date, noon, sum / count, min, max, count, sources));
        }
        return days;
    }

    /** One mark per day when there are two or more readings a day on average (else every reading). */
    boolean perDay(ZoneId zone) {
        if (points.isEmpty()) return false;
        return points.size() >= 2 * days(zone).size();
    }

    /** The index of the day holding this reading, or -1. */
    static int dayOf(List<Day> days, Vital reading) {
        for (int i = 0; i < days.size(); i++) {
            for (Vital v : days.get(i).sources()) if (v == reading) return i;
        }
        return -1;
    }

    private static LocalDate dayOf(Point p, ZoneId zone) {
        return Instant.ofEpochMilli(p.time()).atZone(zone).toLocalDate();
    }

    float average() {
        float sum = 0;
        for (Point p : points) sum += p.value();
        return points.isEmpty() ? 0 : sum / points.size();
    }

    float min() {
        float m = Float.MAX_VALUE;
        for (Point p : points) m = Math.min(m, p.value());
        return points.isEmpty() ? 0 : m;
    }

    float max() {
        float m = -Float.MAX_VALUE;
        for (Point p : points) m = Math.max(m, p.value());
        return points.isEmpty() ? 0 : m;
    }
}
