package com.vitalflow.app.data.account;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * The person's Medical ID (docs/design/lumen-v5-family-emergency-fitness.html): up to three emergency
 * contacts, blood type, allergies and conditions. Medicines are not stored here; they come from Meds.
 *
 * <p>Kept in {@code vital_prefs} as JSON, so the cloud backup of settings carries it
 * ({@link SettingsBackup}) and it is erased with the rest of the account's settings.
 */
public record MedicalId(List<Contact> contacts, String bloodType, String allergies, String conditions) {

    public static final int MAX_CONTACTS = 3;
    /** Stored names (never labels): the English names, shown through strings. */
    public static final List<String> BLOOD_TYPES = List.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");
    public static final List<String> RELATIONS = List.of("Parent", "Partner", "Sibling", "Child", "Friend", "Other");

    static final String KEY = "medical_id";
    /** Whether the Medical ID is shown on the lock screen. */
    public static final String KEY_LOCK_SCREEN = "medical_id_lock";
    private static final String PREFS = "vital_prefs";
    private static final Set<String> BLOOD = Set.copyOf(BLOOD_TYPES);
    /** After BLOOD: building it runs the checks in the constructor. */
    public static final MedicalId EMPTY = new MedicalId(List.of(), "", "", "");

    /** An emergency contact; relation is one of {@link #RELATIONS}. */
    public record Contact(String name, String phone, String relation) {
        public Contact {
            name = clean(name);
            phone = clean(phone);
            relation = RELATIONS.contains(relation) ? relation : "Other";
        }
    }

    public MedicalId {
        List<Contact> kept = new ArrayList<>();
        for (Contact c : contacts) if (!c.phone().isEmpty() && kept.size() < MAX_CONTACTS) kept.add(c);
        contacts = Collections.unmodifiableList(kept);
        bloodType = BLOOD.contains(bloodType) ? bloodType : "";
        allergies = clean(allergies);
        conditions = clean(conditions);
    }

    public boolean isEmpty() {
        return contacts.isEmpty() && bloodType.isEmpty() && allergies.isEmpty() && conditions.isEmpty();
    }

    public boolean canAddContact() {
        return contacts.size() < MAX_CONTACTS;
    }

    public MedicalId withContact(Contact c) {
        List<Contact> list = new ArrayList<>(contacts);
        list.add(c);
        return new MedicalId(list, bloodType, allergies, conditions);
    }

    public MedicalId withContactAt(int index, Contact c) {
        List<Contact> list = new ArrayList<>(contacts);
        list.set(index, c);
        return new MedicalId(list, bloodType, allergies, conditions);
    }

    public MedicalId withoutContactAt(int index) {
        List<Contact> list = new ArrayList<>(contacts);
        list.remove(index);
        return new MedicalId(list, bloodType, allergies, conditions);
    }

    public MedicalId withBloodType(String type) {
        return new MedicalId(contacts, type, allergies, conditions);
    }

    public MedicalId withAllergies(String text) {
        return new MedicalId(contacts, bloodType, text, conditions);
    }

    public MedicalId withConditions(String text) {
        return new MedicalId(contacts, bloodType, allergies, text);
    }

    // ---------------------------------------------------------------- JSON

    public String toJson() {
        JsonObject o = new JsonObject();
        JsonArray list = new JsonArray();
        for (Contact c : contacts) {
            JsonObject item = new JsonObject();
            item.addProperty("name", c.name());
            item.addProperty("phone", c.phone());
            item.addProperty("relation", c.relation());
            list.add(item);
        }
        o.add("contacts", list);
        o.addProperty("bloodType", bloodType);
        o.addProperty("allergies", allergies);
        o.addProperty("conditions", conditions);
        return o.toString();
    }

    /** Never throws: anything missing or unreadable is left empty. */
    public static MedicalId fromJson(@Nullable String json) {
        if (json == null || json.isBlank()) return EMPTY;
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonObject()) return EMPTY;
            JsonObject o = root.getAsJsonObject();
            List<Contact> contacts = new ArrayList<>();
            if (o.get("contacts") instanceof JsonArray list) {
                for (JsonElement e : list) {
                    if (!e.isJsonObject()) continue;
                    JsonObject c = e.getAsJsonObject();
                    contacts.add(new Contact(text(c, "name"), text(c, "phone"), text(c, "relation")));
                }
            }
            return new MedicalId(contacts, text(o, "bloodType"), text(o, "allergies"), text(o, "conditions"));
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException e) {
            return EMPTY;
        }
    }

    // ---------------------------------------------------------------- on the phone

    public static MedicalId load(Context context) {
        return fromJson(prefs(context).getString(KEY, null));
    }

    public static void save(Context context, MedicalId id) {
        prefs(context).edit().putString(KEY, id.toJson()).apply();
    }

    public static boolean onLockScreen(Context context) {
        return prefs(context).getBoolean(KEY_LOCK_SCREEN, false);
    }

    public static void setOnLockScreen(Context context, boolean on) {
        prefs(context).edit().putBoolean(KEY_LOCK_SCREEN, on).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String text(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    private static String clean(@Nullable String s) {
        return s == null ? "" : s.trim();
    }
}
