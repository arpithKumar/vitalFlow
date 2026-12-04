package com.vitalflow.app.ui.home;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.Medication;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The plain rules behind the Home screen (no Android needed). */
public class HomeLogicTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3); // a Thursday

    // --- Streak ---

    @Test
    public void streak_shownWhileItIsCurrent() {
        assertEquals(4, Streak.shown("2026-12-03", 4, TODAY));
        assertEquals(4, Streak.shown("2026-12-02", 4, TODAY));
        assertEquals(0, Streak.shown("2026-11-30", 4, TODAY)); // missed a day
        assertEquals(0, Streak.shown("", 0, TODAY));
    }

    @Test
    public void streak_earnedOncePerDay() {
        assertEquals(5, Streak.earned("2026-12-02", 4, TODAY));
        assertEquals(1, Streak.earned("2026-11-30", 4, TODAY));
        assertEquals(1, Streak.earned("", 0, TODAY));
        assertEquals(Streak.ALREADY_TODAY, Streak.earned("2026-12-03", 4, TODAY));
        assertTrue(Streak.isMilestone(7));
        assertTrue(Streak.isMilestone(30));
        assertTrue(Streak.isMilestone(100));
        assertFalse(Streak.isMilestone(8));
    }

    // --- Next dose and today's doses ---

    private static Medication med(String name, String doseTimes, int frequency, int takenToday, String lastAction) {
        Medication m = new Medication();
        m.setName(name);
        m.setDoseTimes(doseTimes);
        m.setFrequencyPerDay(frequency);
        m.setTimesTakenToday(takenToday);
        m.setLastActionDate(lastAction);
        m.setStartDate("2026-11-01");
        m.setSelectedDays("Everyday");
        return m;
    }

    @Test
    public void nextDose_soonestUpcoming() {
        Medication a = med("A", "1200", 1, 0, null);            // 20:00
        Medication b = med("B", "540,1260", 2, 1, "2026-12-03"); // 09:00 taken, 21:00 next
        NextDose.Result r = NextDose.of(Arrays.asList(b, a), LocalDateTime.of(TODAY, LocalTime.of(18, 0)));
        assertEquals(NextDose.Kind.NEXT, r.kind());
        assertSame(a, r.med());
        assertEquals(LocalTime.of(20, 0), r.time());
    }

    @Test
    public void nextDose_overdueIsShownNotAllDone() {
        Medication a = med("A", "480", 1, 0, null); // 08:00, not taken
        NextDose.Result r = NextDose.of(Collections.singletonList(a), LocalDateTime.of(TODAY, LocalTime.of(18, 0)));
        assertEquals(NextDose.Kind.OVERDUE, r.kind());
        assertSame(a, r.med());
        assertEquals(LocalTime.of(8, 0), r.time());
    }

    @Test
    public void nextDose_allTakenOrNoneDue() {
        Medication taken = med("A", "480", 1, 1, "2026-12-03");
        assertEquals(NextDose.Kind.ALL_DONE,
                NextDose.of(Collections.singletonList(taken), LocalDateTime.of(TODAY, LocalTime.NOON)).kind());
        Medication later = med("B", "480", 1, 0, null);
        later.setStartDate("2026-12-10");
        assertEquals(NextDose.Kind.NONE_TODAY,
                NextDose.of(Collections.singletonList(later), LocalDateTime.of(TODAY, LocalTime.NOON)).kind());
        assertEquals(NextDose.Kind.NO_MEDS, NextDose.of(Collections.emptyList(), LocalDateTime.of(TODAY, LocalTime.NOON)).kind());
    }

    @Test
    public void nextDose_yesterdaysCountIsNotToday() {
        // Taken yesterday (count not reset yet): today's dose is still due.
        Medication a = med("A", "1200", 1, 1, "2026-12-02");
        assertEquals(NextDose.Kind.NEXT,
                NextDose.of(Collections.singletonList(a), LocalDateTime.of(TODAY, LocalTime.NOON)).kind());
    }

    @Test
    public void todaysDoses_countsOnlyMedicationsDueToday() {
        Medication a = med("A", "480,1200", 2, 1, "2026-12-03");
        Medication b = med("B", "480", 1, 1, "2026-12-02");   // yesterday's count
        Medication c = med("C", "480", 1, 0, null);
        c.setStartDate("2026-12-10");                          // not due today
        TodaysDoses d = TodaysDoses.of(Arrays.asList(a, b, c), TODAY);
        assertEquals(3, d.expected());
        assertEquals(1, d.taken());
        assertEquals(33, d.percent());
        assertEquals(0, TodaysDoses.of(Collections.emptyList(), TODAY).expected());
    }

    // --- Greeting, pet, input ---

    @Test
    public void greeting() {
        assertEquals(Greeting.MORNING, Greeting.forHour(0));
        assertEquals(Greeting.MORNING, Greeting.forHour(11));
        assertEquals(Greeting.AFTERNOON, Greeting.forHour(12));
        assertEquals(Greeting.AFTERNOON, Greeting.forHour(16));
        assertEquals(Greeting.EVENING, Greeting.forHour(17));
    }

    @Test
    public void healthPet() {
        assertEquals(HealthPet.THRIVING, HealthPet.of(2000, 2000, 0));
        assertEquals(HealthPet.THRIVING, HealthPet.of(0, 2000, 8000));
        assertEquals(HealthPet.GROWING, HealthPet.of(800, 2000, 0));
        assertEquals(HealthPet.GROWING, HealthPet.of(0, 2000, 3000));
        assertEquals(HealthPet.WILTING, HealthPet.of(100, 2000, 100));
        assertEquals(HealthPet.WILTING, HealthPet.of(100, 0, 0));
    }

    @Test
    public void wholeNumber_readsOnlySensibleInput() {
        assertEquals(Integer.valueOf(250), WholeNumber.parse(" 250 ", 1, 5000));
        assertNull(WholeNumber.parse("", 1, 5000));
        assertNull(WholeNumber.parse("99999999999", 1, 5000));
        assertNull(WholeNumber.parse("0", 1, 5000));
        assertNull(WholeNumber.parse("abc", 1, 5000));
    }

    // --- Seven-day series ---

    @Test
    public void week_hasOneValuePerCalendarDayEndingToday() {
        List<LocalDate> days = Week.ending(TODAY);
        assertEquals(LocalDate.of(2026, 11, 27), days.get(0));
        assertEquals(TODAY, days.get(6));

        List<DailyHealth> logged = Arrays.asList(
                new DailyHealth("2026-12-03", 500, 2000, 0, "0h", 0),
                new DailyHealth("2026-11-29", 250, 2000, 0, "0h", 0),
                new DailyHealth("2026-11-20", 999, 2000, 0, "0h", 0)); // outside the week
        assertArrayEquals(new float[]{0, 0, 250, 0, 0, 0, 500}, Week.water(logged, TODAY), 0.01f);

        List<FoodLog> meals = Arrays.asList(
                new FoodLog("2026-12-03", "08:00", "a", 100, ""),
                new FoodLog("2026-12-03", "13:00", "b", 200, ""),
                new FoodLog("2026-11-27", "13:00", "c", 50, ""));
        assertArrayEquals(new float[]{50, 0, 0, 0, 0, 0, 300}, Week.calories(meals, TODAY), 0.01f);
    }

    // --- Caregiver summary ---

    @Test
    public void caregiverSummary_averagesOnlyLoggedDays() {
        Medication m = med("Metformin", "480", 2, 0, null);
        m.setDosage("500mg");
        String text = CaregiverSummary.text(
                Arrays.asList(new DailyHealth("2026-12-03", 2000, 2000, 6000, "7h 0m", 0),
                        new DailyHealth("2026-12-02", 0, 2000, 0, "0h 0m", 0)),
                Collections.singletonList(m), "7h 0m", "Dec 03, 2026");
        assertTrue(text, text.contains("Avg Hydration: 2000 ml/day"));
        assertTrue(text, text.contains("Avg Steps: 6000 steps/day"));
        assertTrue(text, text.contains("- Metformin (500mg)  | 2x Daily"));
        assertTrue(text, text.contains("Generated on: Dec 03, 2026"));

        String empty = CaregiverSummary.text(Collections.emptyList(), Collections.emptyList(), null, "x");
        assertTrue(empty.contains("- None logged."));
        assertTrue(empty.contains("- Not enough data logged yet."));
    }
}
