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
 * All readings, newest first, under a heading per day (with how many readings that day has),
 * optionally only one type.
 */
final class ReadingDays {

    /** A day's heading ({@code reading} null) or one reading. */
    record Row(LocalDate day, int count, @Nullable Vital reading) {
        boolean isHeading() {
            return reading == null;
        }
    }

    private ReadingDays() {
    }

    /** @param type a stored type ("Heart Rate"…), or null for every type */
    static List<Row> rows(@Nullable List<Vital> readings, @Nullable String type, ZoneId zone) {
        List<Row> rows = new ArrayList<>();
        if (readings == null) return rows;
        List<Vital> shown = new ArrayList<>();
        for (Vital v : readings) {
            if (type == null || type.equals(v.getType())) shown.add(v);
        }
        shown.sort(Comparator.comparingLong(Vital::getTimestamp).reversed());

        int i = 0;
        while (i < shown.size()) {
            LocalDate day = dayOf(shown.get(i), zone);
            int end = i;
            while (end < shown.size() && dayOf(shown.get(end), zone).equals(day)) end++;
            rows.add(new Row(day, end - i, null));
            for (int k = i; k < end; k++) rows.add(new Row(day, 0, shown.get(k)));
            i = end;
        }
        return rows;
    }

    private static LocalDate dayOf(Vital v, ZoneId zone) {
        return Instant.ofEpochMilli(v.getTimestamp()).atZone(zone).toLocalDate();
    }
}
