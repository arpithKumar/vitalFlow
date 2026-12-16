package com.vitalflow.app.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.ui.chatbot.DosesToday;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public class HealthNudgesTest {

    private static final ZoneId UTC = ZoneId.of("UTC");

    /** Periods of 4 days starting on each date (28 days apart): next expected 28 days after the last. */
    private static List<PeriodLog> periods(String... starts) {
        List<PeriodLog> logs = new ArrayList<>();
        for (String s : starts) {
            LocalDate d = LocalDate.parse(s);
            for (int i = 0; i < 4; i++) logs.add(new PeriodLog(d.plusDays(i).toString(), true, 2, ""));
        }
        return logs;
    }

    private static final List<PeriodLog> TWO = periods("2026-10-20", "2026-11-17"); // next: Dec 15

    @Test
    public void cycle_twoDaysBefore_coming() {
        HealthNudges.Cycle c = HealthNudges.cycle(LocalDate.of(2026, 12, 13), TWO, false);
        assertEquals(HealthNudges.CycleKind.COMING, c.kind());
        assertEquals(LocalDate.of(2026, 12, 15), c.expected());
    }

    @Test
    public void cycle_onTheDay_today_andThreeLate_late() {
        assertEquals(HealthNudges.CycleKind.TODAY, HealthNudges.cycle(LocalDate.of(2026, 12, 15), TWO, false).kind());
        assertEquals(HealthNudges.CycleKind.LATE, HealthNudges.cycle(LocalDate.of(2026, 12, 18), TWO, false).kind());
    }

    @Test
    public void cycle_otherDays_nothing() {
        assertNull(HealthNudges.cycle(LocalDate.of(2026, 12, 14), TWO, false));
        assertNull(HealthNudges.cycle(LocalDate.of(2026, 12, 25), TWO, false)); // 10 days late: no nagging
    }

    @Test
    public void cycle_needsTwoPeriods() {
        assertNull(HealthNudges.cycle(LocalDate.of(2026, 12, 13), periods("2026-11-17"), false));
        assertNull(HealthNudges.cycle(LocalDate.of(2026, 12, 13), null, false));
    }

    @Test
    public void cycle_fertileWindow_onlyWhenOn() {
        LocalDate fertileStart = LocalDate.of(2026, 12, 15).minusDays(19); // ovulation − 5
        assertNull(HealthNudges.cycle(fertileStart, TWO, false));
        assertEquals(HealthNudges.CycleKind.FERTILE, HealthNudges.cycle(fertileStart, TWO, true).kind());
    }

    @Test
    public void cycle_keyIsPerKindAndCycle_soItIsSentOnce() {
        HealthNudges.Cycle c = HealthNudges.cycle(LocalDate.of(2026, 12, 13), TWO, false);
        assertEquals("COMING:2026-12-15", c.key());
    }

    @Test
    public void doses_onlyTheOnesNotTaken() {
        List<DosesToday.Dose> doses = Arrays.asList(
                new DosesToday.Dose("Metformin", "500 mg", LocalTime.of(8, 0), DosesToday.Status.TAKEN),
                new DosesToday.Dose("Metformin", "500 mg", LocalTime.of(21, 30), DosesToday.Status.DUE),
                new DosesToday.Dose("Atorvastatin", "10 mg", LocalTime.of(19, 0), DosesToday.Status.OVERDUE));
        List<DosesToday.Dose> left = HealthNudges.dosesLeft(doses);
        assertEquals(2, left.size());
        assertEquals("Atorvastatin", left.get(0).name()); // in time order
        assertTrue(HealthNudges.dosesLeft(Collections.emptyList()).isEmpty());
    }

    private static Vital vital(String type, LocalDateTime when) {
        Vital v = new Vital(type, "120", "80", "mmHg", when.toString(), when.atZone(UTC).toInstant().toEpochMilli(), null, null);
        v.setId(type + when);
        return v;
    }

    @Test
    public void readings_dueAfterAWeek_onlyChosenTypes_neverLogged_skipped() {
        LocalDate today = LocalDate.of(2026, 12, 16);
        List<Vital> vitals = Arrays.asList(
                vital("Blood Pressure", today.minusDays(8).atTime(9, 0)),
                vital("Weight", today.minusDays(2).atTime(9, 0)),
                vital("Heart Rate", today.minusDays(20).atTime(9, 0)));
        List<String> due = HealthNudges.readingsDue(vitals, Set.of("Blood Pressure", "Weight", "Oxygen (SpO2)"), today, UTC);
        assertEquals(List.of("Blood Pressure"), due); // weight is recent, SpO2 never logged, heart rate not chosen
    }
}
