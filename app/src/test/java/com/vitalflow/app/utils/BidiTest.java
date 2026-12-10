package com.vitalflow.app.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class BidiTest {

    @Test
    public void wrapsInALeftToRightIsolate() {
        assertEquals("⁦14/12/2026⁩", Bidi.wrap("14/12/2026"));
    }

    @Test
    public void dropsTheDateFormatsOwnDirectionMarks() {
        // Arabic date formats put right-to-left marks between the parts.
        assertEquals("⁦2026/12/14⁩", Bidi.wrap("2026‏/12‏/14"));
        assertEquals("⁦a b⁩", Bidi.wrap("a‎ ؜b"));
    }
}
