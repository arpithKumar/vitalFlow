package com.vitalflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

public class LoggedAverageTest {

    @Test
    public void daysWithoutALogAreLeftOut() {
        assertEquals(250.0, LoggedAverage.of(new double[]{0, 250, 0, 0, 250}).getAsDouble(), 0.001);
        assertEquals(7.5, LoggedAverage.of(new double[]{7, 0, 8}).getAsDouble(), 0.001);
    }

    @Test
    public void nothingLoggedHasNoAverage() {
        assertFalse(LoggedAverage.of(new double[]{0, 0}).isPresent());
        assertFalse(LoggedAverage.of(new double[0]).isPresent());
    }
}
