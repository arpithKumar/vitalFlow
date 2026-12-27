package com.vitalflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Dose times are minutes after midnight: 480 = 08:00, 1200 = 20:00. */
public class DoseScheduleTest {

    @Test
    public void parse_isSortedUniqueAndIgnoresJunk() {
        assertEquals(Arrays.asList(480, 1200), DoseSchedule.parse("1200, 480,480,abc,-5,1440"));
        assertEquals(Collections.emptyList(), DoseSchedule.parse(null));
        assertEquals(Collections.emptyList(), DoseSchedule.parse(""));
    }

    @Test
    public void format_isCommaSeparated() {
        assertEquals("480,840,1200", DoseSchedule.format(Arrays.asList(480, 840, 1200)));
    }

    @Test
    public void suggest_spreadsTheDosesOverTwelveHours() {
        assertEquals(Collections.singletonList(480), DoseSchedule.suggest(480, 1));
        assertEquals(Arrays.asList(480, 1200), DoseSchedule.suggest(480, 2));         // 8 AM, 8 PM
        assertEquals(Arrays.asList(480, 840, 1200), DoseSchedule.suggest(480, 3));    // 8 AM, 2 PM, 8 PM
        assertEquals(Arrays.asList(480, 720, 960, 1200), DoseSchedule.suggest(480, 4));
    }

    @Test
    public void suggest_pastMidnight_wrapsAndStaysInDayOrder() {
        // First dose 8 PM, twice a day: 8 PM and 8 AM, listed in the order of the day.
        assertEquals(Arrays.asList(480, 1200), DoseSchedule.suggest(1200, 2));
    }

    @Test
    public void resize_fewer_keepsTheEarliest() {
        assertEquals(Arrays.asList(480, 840), DoseSchedule.resize(Arrays.asList(480, 840, 1200), 2));
    }

    @Test
    public void resize_more_keepsTheUsersTimesAndAddsDistinctOnes() {
        // The user moved the second dose to 9 PM; adding a third keeps both and adds 2 PM.
        assertEquals(Arrays.asList(480, 840, 1260), DoseSchedule.resize(Arrays.asList(480, 1260), 3));
        List<Integer> five = DoseSchedule.resize(Collections.singletonList(480), 5);
        assertEquals(5, five.size());
        assertEquals(5, five.stream().distinct().count());
    }

    @Test
    public void fromLegacy_usesTheStoredTimeAndCount() {
        assertEquals(Arrays.asList(540, 1260), DoseSchedule.fromLegacy("09:00 AM", 2));
        // Unreadable time: start at 8 AM rather than losing the reminder.
        assertEquals(Collections.singletonList(480), DoseSchedule.fromLegacy("Morning", 1));
        assertEquals(Collections.singletonList(480), DoseSchedule.fromLegacy(null, 0));
    }

    @Test
    public void nextDose_isTheFirstOneNotTakenYet() {
        List<Integer> doses = Arrays.asList(480, 840, 1200);
        assertEquals(Integer.valueOf(480), DoseSchedule.nextDose(doses, 0));
        assertEquals(Integer.valueOf(1200), DoseSchedule.nextDose(doses, 2));
        assertEquals(null, DoseSchedule.nextDose(doses, 3));
        assertEquals(null, DoseSchedule.nextDose(doses, 9));
    }

    @Test
    public void text_isReadableAndReadsBack() {
        assertEquals("08:00 AM, 08:30 PM", DoseSchedule.toText(Arrays.asList(480, 1230)));
        assertEquals(Arrays.asList(480, 1230), DoseSchedule.fromText("08:30 PM, 08:00 AM"));
        assertEquals(Arrays.asList(480, 1230), DoseSchedule.fromText("08:00 AM;20:30"));
        assertEquals(Collections.emptyList(), DoseSchedule.fromText(""));
        assertEquals(Collections.emptyList(), DoseSchedule.fromText(null));
    }

    @Test
    public void timeOfDay_coversEveryDose() {
        // 8 AM, 5 PM and 10 PM: listed under Morning, Evening and Night.
        assertEquals(new java.util.LinkedHashSet<>(Arrays.asList("Morning", "Evening", "Night")),
                DoseSchedule.timesOfDay(Arrays.asList(480, 1020, 1320)));
        assertEquals(Collections.singleton("Morning"), DoseSchedule.timesOfDay(Arrays.asList(240)));     // 04:00
        assertEquals(Collections.singleton("Afternoon"), DoseSchedule.timesOfDay(Arrays.asList(720)));   // 12:00
        assertEquals(Collections.singleton("Afternoon"), DoseSchedule.timesOfDay(Arrays.asList(1019)));  // 16:59
        assertEquals(Collections.singleton("Evening"), DoseSchedule.timesOfDay(Arrays.asList(1020)));    // 17:00
        assertEquals(Collections.singleton("Evening"), DoseSchedule.timesOfDay(Arrays.asList(1259)));    // 20:59
        assertEquals(Collections.singleton("Night"), DoseSchedule.timesOfDay(Arrays.asList(1260)));      // 21:00
        assertEquals(Collections.singleton("Night"), DoseSchedule.timesOfDay(Arrays.asList(0)));         // midnight
        assertEquals(Collections.singleton("Night"), DoseSchedule.timesOfDay(Arrays.asList(239)));       // 03:59
    }

    @Test
    public void doseIn_findsTheDoseOfAPartOfTheDay() {
        // 9 AM and 5 PM: the Evening dose is the second one; there is none at Night.
        assertEquals(Integer.valueOf(1), DoseSchedule.doseIn(Arrays.asList(540, 1020), "Evening"));
        assertEquals(Integer.valueOf(0), DoseSchedule.doseIn(Arrays.asList(540, 1020), "Morning"));
        assertNull(DoseSchedule.doseIn(Arrays.asList(540, 1020), "Night"));
    }
}
