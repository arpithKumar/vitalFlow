package com.vitalflow.app.data.fitness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

public class WorkoutReminderRuleTest {

    private static final ZoneId ZONE = ZoneId.of("UTC");
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 28);

    private static Workout on(LocalDate day) {
        Workout w = new Workout();
        w.id = day.toString();
        w.startedAt = day.atTime(9, 0).atZone(ZONE).toInstant().toEpochMilli();
        w.endedAt = w.startedAt + 3_600_000L;
        return w;
    }

    @Test
    public void days_areStoredAsIsoNumbers_badPartsIgnored() {
        assertEquals(Set.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), WorkoutReminderRule.days("1,3,5"));
        assertEquals(Set.of(DayOfWeek.SUNDAY), WorkoutReminderRule.days("7, x,9"));
        assertEquals("1,3,5", WorkoutReminderRule.store(Set.of(DayOfWeek.FRIDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)));
    }

    @Test
    public void remindsOnAChosenDay_withoutAWorkoutYet() {
        assertTrue(WorkoutReminderRule.due("1,3,5", MONDAY, List.of(on(MONDAY.minusDays(2))), ZONE));
    }

    @Test
    public void skipsOtherDays_andDaysYouTrained() {
        assertFalse(WorkoutReminderRule.due("1,3,5", MONDAY.plusDays(1), List.of(), ZONE));
        assertFalse(WorkoutReminderRule.due("1,3,5", MONDAY, List.of(on(MONDAY)), ZONE));
    }

    @Test
    public void aWorkoutStillGoing_countsAsTrainingToday() {
        Workout going = on(MONDAY);
        going.endedAt = 0;
        assertFalse(WorkoutReminderRule.due("1", MONDAY, List.of(going), ZONE));
    }
}
