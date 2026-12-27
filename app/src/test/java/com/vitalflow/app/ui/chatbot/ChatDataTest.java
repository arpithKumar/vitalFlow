package com.vitalflow.app.ui.chatbot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.Medication;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class ChatDataTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 7); // a Monday

    private static Medication med(String name, String doseTimes, int frequency, int takenToday, String lastAction) {
        Medication m = new Medication();
        m.setName(name);
        m.setDosage("500mg");
        m.setDoseTimes(doseTimes);
        m.setFrequencyPerDay(frequency);
        m.setTimesTakenToday(takenToday);
        m.setLastActionDate(lastAction);
        m.setStartDate("2026-11-01");
        m.setSelectedDays("Everyday");
        return m;
    }

    // --- "Meds due today": answered by the app, nothing sent ---

    @Test
    public void dosesToday_inTimeOrder_withTakenOverdueAndDue() {
        Medication a = med("Metformin", "480,1200", 2, 1, "2026-12-07"); // 08:00 taken, 20:00 due
        Medication b = med("Vitamin D", "720", 1, 0, null);               // 12:00 missed
        List<DosesToday.Dose> doses = DosesToday.of(Arrays.asList(a, b), LocalDateTime.of(TODAY, LocalTime.of(14, 0)));

        assertEquals(3, doses.size());
        assertEquals(LocalTime.of(8, 0), doses.get(0).time());
        assertEquals(DosesToday.Status.TAKEN, doses.get(0).status());
        assertEquals("Vitamin D", doses.get(1).name());
        assertEquals(DosesToday.Status.OVERDUE, doses.get(1).status());
        assertEquals(DosesToday.Status.DUE, doses.get(2).status());
        assertEquals("500mg", doses.get(2).dosage());
    }

    @Test
    public void dosesToday_aCountFromAnotherDayIsNotTakenToday() {
        Medication a = med("A", "480", 1, 1, "2026-12-06");
        assertEquals(DosesToday.Status.OVERDUE,
                DosesToday.of(Collections.singletonList(a), LocalDateTime.of(TODAY, LocalTime.of(9, 0))).get(0).status());
    }

    @Test
    public void dosesToday_skipsMedsNotScheduledToday() {
        Medication a = med("A", "480", 1, 0, null);
        a.setStartDate("2026-12-20");
        assertTrue(DosesToday.of(Collections.singletonList(a), LocalDateTime.of(TODAY, LocalTime.NOON)).isEmpty());
    }

    // --- "Summarise my week": the numbers sent with the request ---

    @Test
    public void week_oneLinePerDay_oldestFirst_withGapsSaidPlainly() {
        DailyHealth mon = new DailyHealth("2026-12-07", 1500, 2000, 4200, "7h 10m", 4);
        DailyHealth sat = new DailyHealth("2026-12-05", 0, 2000, 0, "0h 0m", 0);
        String text = WeekForAi.text(Arrays.asList(mon, sat), TODAY, 1, 2, com.vitalflow.app.data.account.FocusChoice.ALL);

        String[] lines = text.split("\n");
        assertTrue(lines[0].startsWith("Tue 1 Dec: nothing logged"));
        assertEquals("Sat 5 Dec: water 0 of 2000 ml, steps 0, sleep not logged, mood not logged", lines[4]);
        assertEquals("Mon 7 Dec (today): water 1500 of 2000 ml, steps 4200, sleep 7h 10m, mood 4 of 5", lines[6]);
        assertEquals("Medication doses today: 1 of 2 taken. Earlier days' doses are not recorded.", lines[7]);
    }

    @Test
    public void week_neverContainsTheMedicationNames() {
        String text = WeekForAi.text(Collections.emptyList(), TODAY, 0, 0, com.vitalflow.app.data.account.FocusChoice.ALL);
        assertTrue(text.endsWith("No medication doses are due today."));
        assertFalse(text.contains("Metformin"));
    }
}
