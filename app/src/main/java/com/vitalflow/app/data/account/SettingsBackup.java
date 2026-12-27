package com.vitalflow.app.data.account;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The person's settings in the cloud backup ({@code users/{uid}/settings/prefs}): goals, reminders,
 * coach personality, AI model, streak, backup schedule, theme and the Medical ID. Only the keys listed here are
 * backed up or restored; things about one phone (app lock, Gemini key, crash reports, caches) never are.
 */
public final class SettingsBackup {

    public static final String COLLECTION = "settings";
    public static final String DOCUMENT = "prefs";
    static final String VALUES = "values";
    static final String TYPES = "types";

    private static final String VITAL = "vital_prefs";
    private static final String THEME = "theme_prefs";

    /** The person's choices in vital_prefs. */
    private static final Set<String> VITAL_KEYS = Set.of(
            "onboard_name", "daily_water_goal_ml", "sleep_goal_hours", "step_goal",
            "water_reminder_interval", "notifications",
            "nudge_cycle_on", "nudge_cycle_time", "nudge_doses_on", "nudge_doses_time",
            "nudge_readings_on", "nudge_fertile_on", "nudge_readings_types", "nudge_sleep_on", "nudge_sleep_time",
            "report_reminder_weekly", "report_reminder_monthly",
            "ai_persona", "user_gemini_model",
            "streak_count", "last_streak_date",
            "sync_frequency", "backup_time", "cycle_history_view", "hydration_trend_view",
            MedicalId.KEY, MedicalId.KEY_LOCK_SCREEN, FocusAreas.KEY, FocusAreas.KEY_ASKED, FocusAreas.KEY_FITNESS_ASKED,
            "fitness_week_goal", "fitness_units", "fitness_rest_seconds", "fitness_hc_workouts",
            "fitness_reminder_on", "fitness_reminder_days", "fitness_reminder_time", "fitness_focus_view");
    private static final Set<String> THEME_KEYS = Set.of("theme_mode", "oled_mode");

    private SettingsBackup() {
    }

    /** One setting to write back: its prefs file, key and value (Integer, Long, Float, Boolean, String or Set). */
    public record Write(String file, String key, Object value) {
    }

    /** The cloud document for these settings files' contents. */
    public static Map<String, Object> toDocument(Map<String, ?> vitalPrefs, Map<String, ?> themePrefs) {
        Map<String, Object> values = new HashMap<>();
        Map<String, Object> types = new HashMap<>();
        add(VITAL, VITAL_KEYS, vitalPrefs, values, types);
        add(THEME, THEME_KEYS, themePrefs, values, types);
        Map<String, Object> doc = new HashMap<>();
        doc.put(VALUES, values);
        doc.put(TYPES, types);
        return doc;
    }

    /** What to write back from a cloud document; entries not on the list or not readable are left out. */
    public static List<Write> fromDocument(@Nullable Map<String, Object> doc) {
        List<Write> writes = new ArrayList<>();
        if (doc == null || !(doc.get(VALUES) instanceof Map) || !(doc.get(TYPES) instanceof Map)) return writes;
        Map<?, ?> values = (Map<?, ?>) doc.get(VALUES);
        Map<?, ?> types = (Map<?, ?>) doc.get(TYPES);
        for (Map.Entry<?, ?> e : values.entrySet()) {
            String name = String.valueOf(e.getKey());
            int colon = name.indexOf(':');
            if (colon < 0) continue;
            String file = name.substring(0, colon);
            String key = name.substring(colon + 1);
            boolean listed = (VITAL.equals(file) && VITAL_KEYS.contains(key)) || (THEME.equals(file) && THEME_KEYS.contains(key));
            if (!listed) continue;
            Object value = typed(String.valueOf(types.get(name)), e.getValue());
            if (value != null) writes.add(new Write(file, key, value));
        }
        return writes;
    }

    // ---------------------------------------------------------------- on the phone

    public static Map<String, Object> read(Context context) {
        return toDocument(context.getSharedPreferences(VITAL, Context.MODE_PRIVATE).getAll(),
                context.getSharedPreferences(THEME, Context.MODE_PRIVATE).getAll());
    }

    /** Writes the settings back. The caller reschedules what depends on them. */
    @SuppressWarnings("unchecked")
    public static void apply(Context context, @Nullable Map<String, Object> doc) {
        Map<String, SharedPreferences.Editor> editors = new HashMap<>();
        for (Write w : fromDocument(doc)) {
            SharedPreferences.Editor editor = editors.computeIfAbsent(w.file(),
                    f -> context.getSharedPreferences(f, Context.MODE_PRIVATE).edit());
            Object v = w.value();
            if (v instanceof Integer i) editor.putInt(w.key(), i);
            else if (v instanceof Long l) editor.putLong(w.key(), l);
            else if (v instanceof Float f) editor.putFloat(w.key(), f);
            else if (v instanceof Boolean b) editor.putBoolean(w.key(), b);
            else if (v instanceof Set) editor.putStringSet(w.key(), (Set<String>) v);
            else editor.putString(w.key(), String.valueOf(v));
        }
        for (SharedPreferences.Editor editor : editors.values()) editor.apply();
    }

    private static void add(String file, Set<String> keys, Map<String, ?> prefs, Map<String, Object> values,
                            Map<String, Object> types) {
        for (String key : keys) {
            Object v = prefs.get(key);
            String type = typeOf(v);
            if (type == null) continue;
            values.put(file + ":" + key, v instanceof Set ? new ArrayList<>((Set<?>) v) : v);
            types.put(file + ":" + key, type);
        }
    }

    @Nullable
    private static String typeOf(@Nullable Object v) {
        if (v instanceof Integer) return "int";
        if (v instanceof Long) return "long";
        if (v instanceof Float) return "float";
        if (v instanceof Boolean) return "bool";
        if (v instanceof String) return "string";
        if (v instanceof Set) return "set";
        return null;
    }

    @Nullable
    private static Object typed(String type, @Nullable Object v) {
        if (v == null) return null;
        switch (type) {
            case "int":
                return v instanceof Number n ? (Object) n.intValue() : null;
            case "long":
                return v instanceof Number n ? (Object) n.longValue() : null;
            case "float":
                return v instanceof Number n ? (Object) n.floatValue() : null;
            case "bool":
                return v instanceof Boolean ? v : null;
            case "string":
                return v instanceof String ? v : null;
            case "set":
                if (!(v instanceof Collection)) return null;
                Set<String> set = new HashSet<>();
                for (Object item : (Collection<?>) v) set.add(String.valueOf(item));
                return set;
            default:
                return null;
        }
    }
}
