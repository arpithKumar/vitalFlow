package com.vitalflow.app.ai.safety;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PlausibleTest {

    @Test
    public void calories() {
        assertTrue(Plausible.calories(0));
        assertTrue(Plausible.calories(5000));
        assertFalse(Plausible.calories(-1));
        assertFalse(Plausible.calories(5001));
    }

    @Test
    public void water() {
        assertTrue(Plausible.waterMl(1));
        assertTrue(Plausible.waterMl(3000));
        assertFalse(Plausible.waterMl(0));
        assertFalse(Plausible.waterMl(3001));
    }

    @Test
    public void dosesPerDay() {
        assertTrue(Plausible.dosesPerDay(1));
        assertTrue(Plausible.dosesPerDay(12));
        assertFalse(Plausible.dosesPerDay(0));
        assertFalse(Plausible.dosesPerDay(13));
    }
}
