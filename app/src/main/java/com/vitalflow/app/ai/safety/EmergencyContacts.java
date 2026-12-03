package com.vitalflow.app.ai.safety;

import android.content.Context;
import android.telephony.TelephonyManager;

import androidx.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Who to call in the country the phone is in now (docs/AI_SAFETY.md §3).
 *
 * <p>The country comes from the mobile network the phone is on (changes when travelling), then
 * the SIM, then the phone's language region, so no location permission is needed. Only
 * well-known national numbers are listed here, and they are reviewed before each release; for
 * everything else the card says "your local emergency number" and links to findahelpline.com,
 * which keeps current helplines for every country.
 */
public final class EmergencyContacts {

    private static final String HELPLINE_SITE = "https://findahelpline.com/";

    private static final Set<String> ISO_COUNTRIES = new HashSet<>(Arrays.asList(Locale.getISOCountries()));
    private static final Map<String, String> EMERGENCY = new HashMap<>();
    private static final Map<String, String[]> CRISIS = new HashMap<>();
    private static final Map<String, String[]> POISON = new HashMap<>();

    static {
        // European single emergency number and other countries that use 112.
        for (String c : new String[]{"AT", "BE", "BG", "HR", "CY", "CZ", "DK", "EE", "FI", "FR", "DE",
                "GR", "HU", "IE", "IT", "LV", "LT", "LU", "MT", "NL", "PL", "PT", "RO", "SK", "SI", "ES",
                "SE", "IS", "NO", "CH", "LI", "IN", "TR", "RU", "UA", "NG", "ZA"}) {
            EMERGENCY.put(c, "112");
        }
        for (String c : new String[]{"US", "CA", "MX", "PR", "PH"}) EMERGENCY.put(c, "911");
        for (String c : new String[]{"GB", "HK", "MY", "KE"}) EMERGENCY.put(c, "999");
        EMERGENCY.put("AU", "000");
        EMERGENCY.put("NZ", "111");
        for (String c : new String[]{"JP", "KR", "TW"}) EMERGENCY.put(c, "119");
        EMERGENCY.put("CN", "120");
        EMERGENCY.put("SG", "995");
        EMERGENCY.put("TH", "1669");
        EMERGENCY.put("BR", "192");
        EMERGENCY.put("AE", "998");
        EMERGENCY.put("SA", "997");
        EMERGENCY.put("IL", "101");
        EMERGENCY.put("EG", "123");

        CRISIS.put("US", new String[]{"988 Suicide & Crisis Lifeline", "988"});
        CRISIS.put("CA", new String[]{"9-8-8 Suicide Crisis Helpline", "988"});
        CRISIS.put("GB", new String[]{"Samaritans", "116 123"});
        CRISIS.put("IE", new String[]{"Samaritans", "116 123"});
        CRISIS.put("AU", new String[]{"Lifeline", "13 11 14"});
        CRISIS.put("NZ", new String[]{"Need to talk?", "1737"});
        CRISIS.put("IN", new String[]{"Tele-MANAS", "14416"});

        POISON.put("US", new String[]{"Poison Help", "1-800-222-1222"});
        POISON.put("AU", new String[]{"Poisons Information Centre", "13 11 26"});
        POISON.put("NZ", new String[]{"National Poisons Centre", "0800 764 766"});
    }

    /** The country code (upper case) these contacts are for, or null when it isn't known. */
    @Nullable public final String country;
    /** Null when the country isn't listed: say "your local emergency number" instead. */
    @Nullable public final String emergencyNumber;
    @Nullable public final String crisisName;
    @Nullable public final String crisisNumber;
    @Nullable public final String poisonName;
    @Nullable public final String poisonNumber;
    /** findahelpline.com, opened on the country's page when the country is known. */
    public final String helplineUrl;

    private EmergencyContacts(@Nullable String country, @Nullable JsonObject remote) {
        this.country = country;
        String[] crisis = country == null ? null : CRISIS.get(country);
        String[] poison = country == null ? null : POISON.get(country);
        this.emergencyNumber = pick(remote, "emergencyNumber", country == null ? null : EMERGENCY.get(country));
        this.crisisName = pick(remote, "crisisName", crisis == null ? null : crisis[0]);
        this.crisisNumber = pick(remote, "crisisNumber", crisis == null ? null : crisis[1]);
        this.poisonName = pick(remote, "poisonName", poison == null ? null : poison[0]);
        this.poisonNumber = pick(remote, "poisonNumber", poison == null ? null : poison[1]);
        this.helplineUrl = country == null ? HELPLINE_SITE
                : HELPLINE_SITE + "countries/" + country.toLowerCase(Locale.ROOT);
    }

    public static EmergencyContacts forCountry(@Nullable String countryCode) {
        return forCountry(countryCode, null);
    }

    /**
     * Contacts for a country, with the remote list applied on top of the built-in one. The remote
     * list (Remote Config {@code emergency_contacts}) maps a country code to any of
     * {@code emergencyNumber, crisisName, crisisNumber, poisonName, poisonNumber}; it lets the owner
     * fix or add numbers without an app update. A broken list is ignored.
     */
    public static EmergencyContacts forCountry(@Nullable String countryCode, @Nullable String remoteJson) {
        String c = countryCode == null ? "" : countryCode.trim().toUpperCase(Locale.ROOT);
        String country = ISO_COUNTRIES.contains(c) ? c : null;
        return new EmergencyContacts(country, country == null ? null : remoteEntry(remoteJson, country));
    }

    @Nullable
    private static JsonObject remoteEntry(@Nullable String remoteJson, String country) {
        if (remoteJson == null || remoteJson.trim().isEmpty()) return null;
        try {
            JsonElement all = JsonParser.parseString(remoteJson);
            if (!all.isJsonObject()) return null;
            JsonElement entry = all.getAsJsonObject().get(country);
            return entry != null && entry.isJsonObject() ? entry.getAsJsonObject() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Nullable
    private static String pick(@Nullable JsonObject remote, String field, @Nullable String builtIn) {
        if (remote == null) return builtIn;
        JsonElement v = remote.get(field);
        if (v == null || !v.isJsonPrimitive()) return builtIn;
        String s = v.getAsString().trim();
        return s.isEmpty() ? builtIn : s;
    }

    /** Contacts for the country the phone is in now, using the remote list when one was fetched. */
    public static EmergencyContacts current(Context context, @Nullable String remoteJson) {
        TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
        String network = null;
        String sim = null;
        if (tm != null) {
            try {
                network = tm.getNetworkCountryIso();
                sim = tm.getSimCountryIso();
            } catch (RuntimeException ignored) {
                // Some devices without telephony throw here; fall back to the language region.
            }
        }
        return forCountry(pickCountry(network, sim, Locale.getDefault().getCountry()), remoteJson);
    }

    /** The first known of: mobile network country, SIM country, language region. */
    @Nullable
    static String pickCountry(@Nullable String network, @Nullable String sim, @Nullable String locale) {
        for (String c : new String[]{network, sim, locale}) {
            if (c != null && !c.trim().isEmpty()) return c.trim().toUpperCase(Locale.ROOT);
        }
        return null;
    }

    /** A {@code tel:} link that opens the dialler with the number filled in. */
    public static String dialUri(String number) {
        return "tel:" + number.replaceAll("[^0-9+]", "");
    }
}
