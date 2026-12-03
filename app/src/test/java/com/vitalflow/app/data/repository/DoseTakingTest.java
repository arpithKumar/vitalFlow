package com.vitalflow.app.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.Medication;

import org.junit.Test;

public class DoseTakingTest {

    private static Medication med(int frequency, int taken, int pillsLeft) {
        Medication m = new Medication();
        m.setFrequencyPerDay(frequency);
        m.setTimesTakenToday(taken);
        m.setPillsLeft(pillsLeft);
        return m;
    }

    @Test
    public void takeOne_countsTheDoseAndUsesOnePill() {
        Medication m = med(2, 0, 10);
        assertTrue(DoseTaking.takeOne(m));
        assertEquals(1, m.getTimesTakenToday());
        assertEquals(9, m.getPillsLeft());
    }

    @Test
    public void takeOne_allDosesTaken_changesNothing() {
        Medication m = med(2, 2, 10);
        assertFalse(DoseTaking.takeOne(m));
        assertEquals(2, m.getTimesTakenToday());
        assertEquals(10, m.getPillsLeft());
    }

    @Test
    public void takeOne_noPillsLeft_stillCountsTheDose() {
        Medication m = med(1, 0, 0);
        assertTrue(DoseTaking.takeOne(m));
        assertEquals(1, m.getTimesTakenToday());
        assertEquals(0, m.getPillsLeft());
    }
}
