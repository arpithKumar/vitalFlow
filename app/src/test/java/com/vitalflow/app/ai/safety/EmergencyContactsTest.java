package com.vitalflow.app.ai.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class EmergencyContactsTest {

    @Test
    public void emergencyNumberFollowsTheCountry() {
        assertEquals("112", EmergencyContacts.forCountry("IN").emergencyNumber);
        assertEquals("911", EmergencyContacts.forCountry("us").emergencyNumber);
        assertEquals("999", EmergencyContacts.forCountry("GB").emergencyNumber);
        assertEquals("000", EmergencyContacts.forCountry("AU").emergencyNumber);
        assertEquals("112", EmergencyContacts.forCountry("DE").emergencyNumber);
        assertEquals("119", EmergencyContacts.forCountry("JP").emergencyNumber);
    }

    @Test
    public void crisisAndPoisonLinesWhereListed() {
        EmergencyContacts us = EmergencyContacts.forCountry("US");
        assertEquals("988", us.crisisNumber);
        assertEquals("1-800-222-1222", us.poisonNumber);
        assertEquals("14416", EmergencyContacts.forCountry("IN").crisisNumber);
        assertEquals("116 123", EmergencyContacts.forCountry("GB").crisisNumber);
        assertNull(EmergencyContacts.forCountry("DE").crisisNumber);
    }

    @Test
    public void unknownCountryHasNoNumberAndTheGeneralHelplineSite() {
        for (String c : new String[]{null, "", "ZZ", "xyz"}) {
            EmergencyContacts none = EmergencyContacts.forCountry(c);
            assertNull(none.emergencyNumber);
            assertNull(none.crisisNumber);
            assertEquals("https://findahelpline.com/", none.helplineUrl);
        }
    }

    @Test
    public void helplineSiteOpensOnTheCountryPage() {
        assertEquals("https://findahelpline.com/countries/in", EmergencyContacts.forCountry("IN").helplineUrl);
        assertEquals("https://findahelpline.com/countries/de", EmergencyContacts.forCountry("de").helplineUrl);
    }

    @Test
    public void dialStringKeepsOnlyDigitsAndPlus() {
        assertEquals("tel:18002221222", EmergencyContacts.dialUri("1-800-222-1222"));
        assertEquals("tel:116123", EmergencyContacts.dialUri("116 123"));
    }

    @Test
    public void currentCountryPrefersTheNetworkThenSimThenLanguage() {
        assertEquals("FR", EmergencyContacts.pickCountry("fr", "in", "IN"));
        assertEquals("IN", EmergencyContacts.pickCountry("", "in", "US"));
        assertEquals("US", EmergencyContacts.pickCountry(null, null, "US"));
        assertNull(EmergencyContacts.pickCountry(null, " ", ""));
    }

    @Test
    public void remoteListOverridesAndAddsCountries() {
        String remote = "{\"DE\":{\"crisisName\":\"Telefonseelsorge\",\"crisisNumber\":\"0800 111 0 111\"},"
                + "\"PK\":{\"emergencyNumber\":\"1122\"}}";
        EmergencyContacts de = EmergencyContacts.forCountry("DE", remote);
        assertEquals("112", de.emergencyNumber);
        assertEquals("0800 111 0 111", de.crisisNumber);
        assertEquals("1122", EmergencyContacts.forCountry("pk", remote).emergencyNumber);
        assertEquals("911", EmergencyContacts.forCountry("US", remote).emergencyNumber);
    }

    @Test
    public void brokenRemoteListIsIgnored() {
        assertEquals("112", EmergencyContacts.forCountry("IN", "{not json").emergencyNumber);
        assertEquals("112", EmergencyContacts.forCountry("IN", "{\"IN\":42}").emergencyNumber);
        assertEquals("112", EmergencyContacts.forCountry("IN", null).emergencyNumber);
    }
}
