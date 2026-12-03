package com.vitalflow.app.data.repository;

import static org.junit.Assert.assertEquals;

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
        assertEquals(DoseTaking.Result.TAKEN_WITH_PILL, DoseTaking.takeOne(m));
        assertEquals(1, m.getTimesTakenToday());
        assertEquals(9, m.getPillsLeft());
    }

    @Test
    public void takeOne_allDosesTaken_changesNothing() {
        Medication m = med(2, 2, 10);
        assertEquals(DoseTaking.Result.NOT_TAKEN, DoseTaking.takeOne(m));
        assertEquals(2, m.getTimesTakenToday());
        assertEquals(10, m.getPillsLeft());
    }

    @Test
    public void takeOne_noPillsLeft_stillCountsTheDose() {
        Medication m = med(1, 0, 0);
        assertEquals(DoseTaking.Result.TAKEN_WITHOUT_PILL, DoseTaking.takeOne(m));
        assertEquals(1, m.getTimesTakenToday());
        assertEquals(0, m.getPillsLeft());
    }

    @Test
    public void untakeOne_givesThePillBackOnlyWhenOneWasUsed() {
        Medication m = med(2, 1, 4);
        DoseTaking.untakeOne(m, true);
        assertEquals(0, m.getTimesTakenToday());
        assertEquals(5, m.getPillsLeft());
        Medication n = med(2, 1, 0);
        DoseTaking.untakeOne(n, false);
        assertEquals(0, n.getTimesTakenToday());
        assertEquals(0, n.getPillsLeft());
    }

    @Test
    public void untakeOne_nothingTaken_changesNothing() {
        Medication m = med(2, 0, 4);
        DoseTaking.untakeOne(m, true);
        assertEquals(0, m.getTimesTakenToday());
        assertEquals(4, m.getPillsLeft());
    }
}
