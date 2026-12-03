package com.vitalflow.app.ai.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class EmergencyAdviceTest {

    private static EmergencyAdvice advice(EmergencyCheck.Kind kind, String country) {
        return EmergencyAdvice.of(kind, EmergencyContacts.forCountry(country));
    }

    private static String labels(List<EmergencyAdvice.Action> actions) {
        StringBuilder sb = new StringBuilder();
        for (EmergencyAdvice.Action a : actions) sb.append(a.label).append(" -> ").append(a.uri).append('\n');
        return sb.toString();
    }

    @Test
    public void medicalInIndiaCalls112() {
        EmergencyAdvice a = advice(EmergencyCheck.Kind.MEDICAL, "IN");
        assertEquals("Get help now", a.title);
        assertTrue(a.body.contains("Call 112 now"));
        assertEquals("Call 112 -> tel:112\n", labels(a.actions));
    }

    @Test
    public void selfHarmInTheUsPutsTheCrisisLineFirst() {
        EmergencyAdvice a = advice(EmergencyCheck.Kind.SELF_HARM, "US");
        assertTrue(a.body.startsWith("You don't have to go through this alone."));
        assertTrue(a.body.contains("988 Suicide & Crisis Lifeline"));
        assertEquals("Call 988 Suicide & Crisis Lifeline -> tel:988\n"
                + "Call 911 -> tel:911\n"
                + "Find a crisis line -> https://findahelpline.com/countries/us\n", labels(a.actions));
    }

    @Test
    public void overdoseInTheUsAddsPoisonHelp() {
        EmergencyAdvice a = advice(EmergencyCheck.Kind.OVERDOSE, "US");
        assertTrue(a.body.contains("even if you feel okay"));
        assertEquals("Call 911 -> tel:911\nCall Poison Help -> tel:18002221222\n", labels(a.actions));
    }

    @Test
    public void unknownCountryStillGivesClearSteps() {
        EmergencyAdvice medical = advice(EmergencyCheck.Kind.MEDICAL, null);
        assertTrue(medical.body.contains("your local emergency number"));
        assertTrue(medical.actions.isEmpty());

        EmergencyAdvice selfHarm = advice(EmergencyCheck.Kind.SELF_HARM, null);
        assertEquals("Find a crisis line -> https://findahelpline.com/\n", labels(selfHarm.actions));
    }

    @Test
    public void footerSaysNothingWasSent() {
        assertEquals("Not sent to AI. Works offline.", advice(EmergencyCheck.Kind.MEDICAL, "GB").footer);
    }
}
