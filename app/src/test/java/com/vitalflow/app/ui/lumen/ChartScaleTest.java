package com.vitalflow.app.ui.lumen;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ChartScaleTest {

    @Test
    public void heartRate_gets60_80_100() {
        assertArrayEquals(new float[]{60, 80, 100}, ChartScale.ticks(52, 108, 3), 0.001f);
    }

    @Test
    public void ticksFallInsideTheRange_withARoundStep() {
        float[] t = ChartScale.ticks(63.2f, 71.9f, 3); // weight in kg
        assertTrue(t.length >= 2);
        for (float v : t) assertTrue(v >= 63.2f && v <= 71.9f);
        float step = t[1] - t[0];
        assertTrue(step == 1 || step == 2 || step == 2.5f || step == 5);
    }

    @Test
    public void oxygen_narrowRange() {
        float[] t = ChartScale.ticks(93, 100, 3);
        for (float v : t) assertTrue(v >= 93 && v <= 100);
        assertTrue(t.length >= 2);
    }

    @Test
    public void flatData_stillGivesATick() {
        assertTrue(ChartScale.ticks(70, 70, 3).length >= 1);
    }
}
