package com.vitalflow.app.data.account;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

public class SettingsBackupTest {

    private static Map<String, Object> vitalPrefs() {
        Map<String, Object> p = new HashMap<>();
        p.put("daily_water_goal_ml", 2500);
        p.put("sleep_goal_hours", 7.5f);
        p.put("ai_persona", "Zen");
        p.put("nudge_cycle_on", false);
        p.put("nudge_readings_types", new HashSet<>(Arrays.asList("Blood pressure", "Weight")));
        p.put("streak_count", 12);
        p.put("last_sync_timestamp", 1798371073413L);  // about this phone: not backed up
        p.put("user_gemini_key", "secret");             // never leaves the phone
        p.put("biometric_enabled", true);               // a choice for each phone
        return p;
    }

    @Test
    public void onlyThePersonsChoices_areBackedUp() {
        Map<String, Object> doc = SettingsBackup.toDocument(vitalPrefs(), Map.of("theme_mode", "dark"));
        @SuppressWarnings("unchecked")
        Map<String, Object> values = (Map<String, Object>) doc.get(SettingsBackup.VALUES);
        assertTrue(values.containsKey("vital_prefs:daily_water_goal_ml"));
        assertTrue(values.containsKey("theme_prefs:theme_mode"));
        assertFalse(values.containsKey("vital_prefs:user_gemini_key"));
        assertFalse(values.containsKey("vital_prefs:biometric_enabled"));
        assertFalse(values.containsKey("vital_prefs:last_sync_timestamp"));
    }

    @Test
    public void valuesComeBackWithTheirTypes() {
        Map<String, Object> doc = SettingsBackup.toDocument(vitalPrefs(), Map.of("theme_mode", "dark", "oled_mode", true));
        // Firestore hands numbers back as Long and Double.
        @SuppressWarnings("unchecked")
        Map<String, Object> values = new HashMap<>((Map<String, Object>) doc.get(SettingsBackup.VALUES));
        values.put("vital_prefs:daily_water_goal_ml", 2500L);
        values.put("vital_prefs:sleep_goal_hours", 7.5d);
        values.put("vital_prefs:nudge_readings_types", Arrays.asList("Blood pressure", "Weight"));
        Map<String, Object> fromCloud = new HashMap<>(doc);
        fromCloud.put(SettingsBackup.VALUES, values);

        Map<String, Object> restored = new HashMap<>();
        List<SettingsBackup.Write> writes = SettingsBackup.fromDocument(fromCloud);
        for (SettingsBackup.Write w : writes) restored.put(w.file() + ":" + w.key(), w.value());

        assertEquals(2500, restored.get("vital_prefs:daily_water_goal_ml"));
        assertEquals(7.5f, restored.get("vital_prefs:sleep_goal_hours"));
        assertEquals("Zen", restored.get("vital_prefs:ai_persona"));
        assertEquals(false, restored.get("vital_prefs:nudge_cycle_on"));
        assertEquals(12, restored.get("vital_prefs:streak_count"));
        assertEquals(new HashSet<>(Arrays.asList("Blood pressure", "Weight")), restored.get("vital_prefs:nudge_readings_types"));
        assertEquals("dark", restored.get("theme_prefs:theme_mode"));
        assertEquals(true, restored.get("theme_prefs:oled_mode"));
    }

    @Test
    public void unknownOrBrokenEntries_areIgnored() {
        Map<String, Object> values = new HashMap<>();
        values.put("vital_prefs:user_gemini_key", "injected");   // not on the list: never written
        values.put("vital_prefs:streak_count", "not a number");
        Map<String, Object> types = new HashMap<>();
        types.put("vital_prefs:user_gemini_key", "string");
        types.put("vital_prefs:streak_count", "int");
        Map<String, Object> doc = new HashMap<>();
        doc.put(SettingsBackup.VALUES, values);
        doc.put(SettingsBackup.TYPES, types);
        assertTrue(SettingsBackup.fromDocument(doc).isEmpty());
        assertTrue(SettingsBackup.fromDocument(new HashMap<>()).isEmpty());
    }

    @Test
    public void medicalIdAndItsLockScreenChoice_areBackedUpAndRestored() {
        String card = MedicalId.EMPTY.withBloodType("B+").toJson();
        Map<String, Object> doc = SettingsBackup.toDocument(
                Map.of("medical_id", card, "medical_id_lock", true), Map.of());
        List<SettingsBackup.Write> writes = SettingsBackup.fromDocument(doc);
        assertTrue(writes.contains(new SettingsBackup.Write("vital_prefs", "medical_id", card)));
        assertTrue(writes.contains(new SettingsBackup.Write("vital_prefs", "medical_id_lock", true)));
    }
}
