package com.vitalflow.app.ui.theme;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;

import com.vitalflow.app.R;

import java.util.Locale;

/**
 * Light, dark or the phone's setting, and OLED true black. Colours come from the Lumen tokens,
 * which have dark values in values-night; this only decides which set Android uses.
 */
public enum ThemeMode {
    SYSTEM, LIGHT, DARK;

    private static final String PREFS = "theme_prefs";
    private static final String KEY_MODE = "theme_mode";
    /** The old Dark Mode switch, read once to carry the user's choice over. */
    private static final String KEY_OLD_DARK = "is_dark_mode";
    private static final String KEY_OLED = "oled_mode";

    /** The saved choice; without one, the old switch's value if it was ever set, else the phone's setting. */
    static ThemeMode from(@Nullable String saved, @Nullable Boolean oldDarkSwitch) {
        if (saved != null) {
            for (ThemeMode m : values()) {
                if (m.name().toLowerCase(Locale.ROOT).equals(saved)) return m;
            }
            return SYSTEM;
        }
        if (oldDarkSwitch == null) return SYSTEM;
        return oldDarkSwitch ? DARK : LIGHT;
    }

    int nightMode() {
        return switch (this) {
            case LIGHT -> AppCompatDelegate.MODE_NIGHT_NO;
            case DARK -> AppCompatDelegate.MODE_NIGHT_YES;
            default -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        };
    }

    static boolean useOled(boolean oledOn, boolean appIsDark) {
        return oledOn && appIsDark;
    }

    // --- Saved setting ---

    public static ThemeMode saved(Context context) {
        SharedPreferences prefs = prefs(context);
        return from(prefs.getString(KEY_MODE, null),
                prefs.contains(KEY_OLD_DARK) ? prefs.getBoolean(KEY_OLD_DARK, false) : null);
    }

    /** Saves and applies the choice (open screens are redrawn by Android). */
    public static void choose(Context context, ThemeMode mode) {
        prefs(context).edit().putString(KEY_MODE, mode.name().toLowerCase(Locale.ROOT)).remove(KEY_OLD_DARK).apply();
        AppCompatDelegate.setDefaultNightMode(mode.nightMode());
    }

    /** Call at app start, before any screen is created. */
    public static void applySaved(Context context) {
        AppCompatDelegate.setDefaultNightMode(saved(context).nightMode());
    }

    public static boolean isOledOn(Context context) {
        return prefs(context).getBoolean(KEY_OLED, false);
    }

    public static void setOled(Context context, boolean on) {
        prefs(context).edit().putBoolean(KEY_OLED, on).apply();
    }

    /** Whether this screen is currently dark (the phone's setting or the user's choice). */
    public static boolean isDark(Context context) {
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    /**
     * Uses the OLED black theme when it is on and the screen is dark. Call in the activity's
     * onCreate before super.onCreate (after installSplashScreen, which sets the normal theme).
     */
    public static void applyOled(Activity activity) {
        if (useOled(isOledOn(activity), isDark(activity))) activity.setTheme(R.style.Theme_VitalFlow_OLED);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
