package com.vitalflow.app.security;

import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** SharedPreferences held in a map, for JVM tests. Only what SecretStore uses is implemented. */
final class InMemoryPrefs implements SharedPreferences {

    final Map<String, Object> values = new HashMap<>();

    @Override public Map<String, ?> getAll() { return new HashMap<>(values); }
    @Nullable @Override public String getString(String key, @Nullable String defValue) {
        Object v = values.get(key);
        return v instanceof String ? (String) v : defValue;
    }
    @Override public boolean contains(String key) { return values.containsKey(key); }
    @Override public Editor edit() { return new MapEditor(); }

    @Nullable @Override public Set<String> getStringSet(String key, @Nullable Set<String> defValues) { throw new UnsupportedOperationException(); }
    @Override public int getInt(String key, int defValue) { throw new UnsupportedOperationException(); }
    @Override public long getLong(String key, long defValue) { throw new UnsupportedOperationException(); }
    @Override public float getFloat(String key, float defValue) { throw new UnsupportedOperationException(); }
    @Override public boolean getBoolean(String key, boolean defValue) { throw new UnsupportedOperationException(); }
    @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { throw new UnsupportedOperationException(); }
    @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { throw new UnsupportedOperationException(); }

    private final class MapEditor implements Editor {
        private final Map<String, Object> pending = new HashMap<>();
        private final Set<String> removed = new java.util.HashSet<>();

        @Override public Editor putString(String key, @Nullable String value) { pending.put(key, value); return this; }
        @Override public Editor remove(String key) { removed.add(key); return this; }
        @Override public boolean commit() { apply(); return true; }
        @Override public void apply() {
            for (String key : removed) values.remove(key);
            values.putAll(pending);
        }

        @Override public Editor putStringSet(String key, @Nullable Set<String> values) { throw new UnsupportedOperationException(); }
        @Override public Editor putInt(String key, int value) { throw new UnsupportedOperationException(); }
        @Override public Editor putLong(String key, long value) { throw new UnsupportedOperationException(); }
        @Override public Editor putFloat(String key, float value) { throw new UnsupportedOperationException(); }
        @Override public Editor putBoolean(String key, boolean value) { throw new UnsupportedOperationException(); }
        @Override public Editor clear() { throw new UnsupportedOperationException(); }
    }
}
