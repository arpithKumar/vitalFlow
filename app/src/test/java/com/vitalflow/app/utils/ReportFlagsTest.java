package com.vitalflow.app.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ReportFlagsTest {

    @Test
    public void heartRateAbove100_isFlagged() {
        assertTrue(ReportFlags.outOfRange("Heart Rate", "101"));
        assertFalse(ReportFlags.outOfRange("Heart Rate", "100"));
    }

    @Test
    public void oxygenBelow95_isFlagged() {
        assertTrue(ReportFlags.outOfRange("Oxygen (SpO2)", "94"));
        assertFalse(ReportFlags.outOfRange("Oxygen (SpO2)", "95"));
    }

    @Test
    public void decimalsAreRead() {
        assertTrue(ReportFlags.outOfRange("Heart Rate", "100.5"));
    }

    @Test
    public void otherTypesAndBadValues_areNotFlagged() {
        assertFalse(ReportFlags.outOfRange("Weight", "250"));
        assertFalse(ReportFlags.outOfRange("Heart Rate", "fast"));
        assertFalse(ReportFlags.outOfRange(null, null));
    }
}
