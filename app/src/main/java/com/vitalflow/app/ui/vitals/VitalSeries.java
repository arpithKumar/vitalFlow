package com.vitalflow.app.ui.vitals;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.Vital;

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
