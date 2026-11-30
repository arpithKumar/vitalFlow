package com.vitalflow.app.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Acting once on a value that LiveData hands out again to every new view. */
public class OnlyOnceTest {

    private final OnlyOnce<String> once = new OnlyOnce<>();

    @Test
    public void claim_aValueArrivingForTheFirstTime_true() {
        assertTrue(once.claim("report"));
    }

    @Test
    public void claim_theSameValueDeliveredAgain_false() {
        String report = "report";
        once.claim(report);

        assertFalse(once.claim(report));
    }

    @Test
    public void claim_theNextValue_true() {
        once.claim("first report");

        assertTrue(once.claim("second report"));
    }

    @Test
    public void claim_aNewValueWithTheSameContent_true() {
        // Two exports in a row can produce equal reports; each one is still a request of its own.
        once.claim(new String("report"));

        assertTrue(once.claim(new String("report")));
    }

    @Test
    public void claim_null_false() {
        assertFalse(once.claim(null));
    }
}
