package com.vitalflow.app.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ReadableTextTest {

    @Test
    public void lightBackgroundsNeedDarkText() {
        assertFalse(ReadableText.isDark(0xFFFEF2F2)); // pale pink (delete bar, light theme)
        assertFalse(ReadableText.isDark(0xFFFFFFFF));
        assertFalse(ReadableText.isDark(0xFFE0F2F1));
    }

    @Test
    public void darkBackgroundsNeedLightText() {
        assertTrue(ReadableText.isDark(0xFF450A0A)); // delete bar, dark theme
        assertTrue(ReadableText.isDark(0xFF00897B)); // primary teal
        assertTrue(ReadableText.isDark(0xFF000000));
    }
}
