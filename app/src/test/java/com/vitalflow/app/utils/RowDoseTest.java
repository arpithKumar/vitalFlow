package com.vitalflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class RowDoseTest {

    // 09:00 and 17:00, as in the reported case.
    private static final List<Integer> TWICE = Arrays.asList(540, 1020);

    @Test
    public void all_showsTheFirstDoseNotTaken() {
        RowDose r = RowDose.of(TWICE, 0, null, 23 * 60);
        assertEquals(540, r.minutes());
        assertTrue(r.overdue());
    }

    @Test
    public void all_onceEveryDoseIsTaken_showsTheLastOne() {
        RowDose r = RowDose.of(TWICE, 2, null, 23 * 60);
        assertEquals(1020, r.minutes());
        assertFalse(r.overdue());
    }

    @Test
    public void section_showsItsOwnDose_notTheMorningOne() {
        // Under Evening at 22:53 the 17:00 dose is the one that is overdue, not 09:00.
        RowDose r = RowDose.of(TWICE, 0, DoseSchedule.EVENING, 22 * 60 + 53);
        assertEquals(1020, r.minutes());
        assertTrue(r.overdue());
    }

    @Test
    public void section_beforeItsTime_isNotOverdue() {
        RowDose r = RowDose.of(TWICE, 0, DoseSchedule.EVENING, 10 * 60);
        assertEquals(1020, r.minutes());
        assertFalse(r.overdue());
    }

    @Test
    public void section_takenDose_isNotOverdue() {
        RowDose r = RowDose.of(TWICE, 2, DoseSchedule.EVENING, 22 * 60);
        assertFalse(r.overdue());
    }

    @Test
    public void section_withNoDoseInIt_fallsBackToTheNextDose() {
        RowDose r = RowDose.of(TWICE, 1, DoseSchedule.NIGHT, 22 * 60);
        assertEquals(1020, r.minutes());
    }
}
