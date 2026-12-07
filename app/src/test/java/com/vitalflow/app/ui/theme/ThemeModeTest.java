package com.vitalflow.app.ui.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.appcompat.app.AppCompatDelegate;

import org.junit.Test;

public class ThemeModeTest {

    @Test
    public void savedChoice_wins() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.from("light", true));
        assertEquals(ThemeMode.DARK, ThemeMode.from("dark", null));
        assertEquals(ThemeMode.SYSTEM, ThemeMode.from("system", false));
    }

    /** The old Dark Mode switch: an explicit choice is kept; never touched means follow the phone. */
    @Test
    public void oldSwitch_isCarriedOver() {
        assertEquals(ThemeMode.DARK, ThemeMode.from(null, true));
        assertEquals(ThemeMode.LIGHT, ThemeMode.from(null, false));
        assertEquals(ThemeMode.SYSTEM, ThemeMode.from(null, null));
        assertEquals(ThemeMode.SYSTEM, ThemeMode.from("something-else", null));
    }

    @Test
    public void nightModes() {
        assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, ThemeMode.SYSTEM.nightMode());
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, ThemeMode.LIGHT.nightMode());
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, ThemeMode.DARK.nightMode());
    }

    /** OLED black only applies while the app is actually dark. */
    @Test
    public void oled_onlyWhenDark() {
        assertTrue(ThemeMode.useOled(true, true));
        assertFalse(ThemeMode.useOled(true, false));
        assertFalse(ThemeMode.useOled(false, true));
    }
}
