package com.vitalflow.app.ui.main;

import static org.junit.Assert.assertArrayEquals;

import com.vitalflow.app.R;
import com.vitalflow.app.data.account.FocusChoice;

import org.junit.Test;

public class BarTabsTest {

    private static final int HOME = R.id.homeFragment, MEDS = R.id.medsFragment, VITALS = R.id.vitalsFragment;

    @Test
    public void everythingOn_fiveTabs_fitnessLast() {
        assertArrayEquals(new int[]{HOME, MEDS, VITALS, R.id.periodFragment, R.id.fitnessFragment},
                BarTabs.of(FocusChoice.ALL));
    }

    @Test
    public void cycleOnFitnessOff_asBefore() {
        assertArrayEquals(new int[]{HOME, MEDS, VITALS, R.id.periodFragment},
                BarTabs.of(FocusChoice.parse("Medicines,Cycle")));
    }

    @Test
    public void cycleOffFitnessOn_fitnessTakesTheLastPlace() {
        assertArrayEquals(new int[]{HOME, MEDS, VITALS, R.id.fitnessFragment},
                BarTabs.of(FocusChoice.parse("Medicines,Fitness")));
    }

    @Test
    public void neither_theHealthReportAsToday() {
        assertArrayEquals(new int[]{HOME, MEDS, VITALS, R.id.reportFragment},
                BarTabs.of(FocusChoice.parse("Medicines")));
    }
}
