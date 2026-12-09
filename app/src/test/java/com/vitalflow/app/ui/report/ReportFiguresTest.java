package com.vitalflow.app.ui.report;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.utils.DateKeys;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Today's adherence and the latest reading of each type, as the Report shows them. */
public class ReportFiguresTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);

    private static Medication med(int perDay, int taken, String lastAction, String start, String end) {
        Medication m = new Medication();
        m.setName("M");
        m.setFrequencyPerDay(perDay);
        m.setTimesTakenToday(taken);
        m.setLastActionDate(lastAction);
        m.setStartDate(start);
        m.setEndDate(end);
        m.setSelectedDays("Everyday");
        return m;
    }

    private static Vital vital(String type, String value, long time) {
        return new Vital(type, value, null, "x", "2026-12-07 10:00:00", time, null, null);
    }

    @Test
    public void adherence_countsTodaysDosesOfMedicinesDueToday() {
        String today = DateKeys.day(TODAY);
        List<Medication> meds = Arrays.asList(
                med(2, 2, today, "2026-11-01", null),
                med(1, 0, today, "2026-11-01", null),
                // Ended: not due today, so not counted.
                med(3, 0, null, "2026-11-01", "2026-11-30"));
        TodayAdherence a = TodayAdherence.of(meds, TODAY);
        assertEquals(2, a.taken());
        assertEquals(3, a.expected());
        assertEquals(66, a.percent());
        assertEquals(TodayAdherence.Level.GOOD, a.level());
    }

    @Test
    public void adherence_ignoresACountSavedOnAnotherDay() {
        TodayAdherence a = TodayAdherence.of(Collections.singletonList(med(2, 2, "2026-12-08", "2026-11-01", null)), TODAY);
        assertEquals(0, a.taken());
        assertEquals(TodayAdherence.Level.LOW, a.level());
    }

    @Test
    public void adherence_neverCountsMoreThanTheDosesDue() {
        TodayAdherence a = TodayAdherence.of(Collections.singletonList(med(1, 3, DateKeys.day(TODAY), "2026-11-01", null)), TODAY);
        assertEquals(1, a.taken());
        assertEquals(100, a.percent());
        assertEquals(TodayAdherence.Level.GREAT, a.level());
    }

    @Test
    public void adherence_withNothingDueIsNone() {
        assertEquals(TodayAdherence.Level.NONE, TodayAdherence.of(Collections.emptyList(), TODAY).level());
    }

    @Test
    public void latest_keepsTheNewestOfEachTypeInScreenOrder() {
        List<Vital> latest = LatestVitals.of(Arrays.asList(
                vital("Weight", "70", 5),
                vital("Heart Rate", "70", 1),
                vital("Heart Rate", "75", 9),
                vital("Oxygen (SpO2)", "98", 3)));
        assertEquals(3, latest.size());
        assertEquals("Heart Rate", latest.get(0).getType());
        assertEquals("75", latest.get(0).getValue1());
        assertEquals("Oxygen (SpO2)", latest.get(1).getType());
        assertEquals("Weight", latest.get(2).getType());
    }

    @Test
    public void latest_ofNothingIsEmpty() {
        assertTrue(LatestVitals.of(null).isEmpty());
    }
}
