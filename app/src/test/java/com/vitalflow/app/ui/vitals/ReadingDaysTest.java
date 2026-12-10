package com.vitalflow.app.ui.vitals;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.Vital;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;

public class ReadingDaysTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/London");

    private static Vital v(String type, String when) {
        long ts = LocalDateTime.parse(when).atZone(ZONE).toInstant().toEpochMilli();
        return new Vital(type, "70", null, "bpm", when, ts, "", "");
    }

    @Test
    public void groupsByDay_newestFirst_withCounts() {
        Vital a = v("Heart Rate", "2026-12-10T09:00");
        Vital b = v("Weight", "2026-12-10T07:00");
        Vital c = v("Heart Rate", "2026-12-08T21:00");
        // Given out of order: the screen still shows newest first.
        List<ReadingDays.Row> rows = ReadingDays.rows(List.of(c, a, b), null, ZONE);

        assertEquals(5, rows.size());
        assertEquals(LocalDate.parse("2026-12-10"), rows.get(0).day());
        assertEquals(2, rows.get(0).count());
        assertNull(rows.get(0).reading());
        assertSame(a, rows.get(1).reading());
        assertSame(b, rows.get(2).reading());
        assertEquals(LocalDate.parse("2026-12-08"), rows.get(3).day());
        assertEquals(1, rows.get(3).count());
        assertSame(c, rows.get(4).reading());
    }

    @Test
    public void filtersByType_andDropsEmptyDays() {
        Vital a = v("Heart Rate", "2026-12-10T09:00");
        Vital b = v("Weight", "2026-12-09T07:00");
        List<ReadingDays.Row> rows = ReadingDays.rows(List.of(a, b), "Weight", ZONE);

        assertEquals(2, rows.size());
        assertEquals(LocalDate.parse("2026-12-09"), rows.get(0).day());
        assertSame(b, rows.get(1).reading());
    }

    @Test
    public void readingsCloseToMidnight_belongToTheirLocalDay() {
        Vital late = v("Heart Rate", "2026-12-09T23:59");
        Vital early = v("Heart Rate", "2026-12-10T00:01");
        List<ReadingDays.Row> rows = ReadingDays.rows(List.of(late, early), null, ZONE);

        assertEquals(LocalDate.parse("2026-12-10"), rows.get(0).day());
        assertEquals(LocalDate.parse("2026-12-09"), rows.get(2).day());
    }

    @Test
    public void nothing_givesNoRows() {
        assertTrue(ReadingDays.rows(Collections.emptyList(), null, ZONE).isEmpty());
        assertTrue(ReadingDays.rows(null, "Weight", ZONE).isEmpty());
    }
}
