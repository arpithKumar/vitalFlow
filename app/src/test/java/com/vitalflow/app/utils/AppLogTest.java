package com.vitalflow.app.utils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;

public class AppLogTest {

    /** A report carries our description, the error type and where it happened; never the error's own text. */
    @Test
    public void reported_keepsTypeAndPlace_dropsTheMessage() {
        IOException original = new IOException("Metformin 500mg for jane@example.com");
        Throwable reported = AppLog.forReport("MedsScreen", "Medication not saved", original);

        assertEquals("MedsScreen: Medication not saved (java.io.IOException)", reported.getMessage());
        assertFalse(reported.getMessage().contains("Metformin"));
        assertArrayEquals(original.getStackTrace(), reported.getStackTrace());
        assertNull(reported.getCause());
    }

    @Test
    public void reported_namesTheRootCauseType_withoutItsText() {
        Throwable wrapped = new RuntimeException("outer secret", new IllegalStateException("inner secret"));
        String message = AppLog.forReport("Sync", "Backup failed", wrapped).getMessage();

        assertTrue(message.contains("java.lang.RuntimeException"));
        assertTrue(message.contains("caused by java.lang.IllegalStateException"));
        assertFalse(message.contains("secret"));
    }
}
