package com.vitalflow.app.ai.safety;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ReplyFilterTest {

    private static void blocked(String... replies) {
        for (String r : replies) assertEquals(r, ReplyFilter.SAFE_REPLACEMENT, ReplyFilter.apply(r));
    }

    private static void kept(String... replies) {
        for (String r : replies) assertEquals(r, r, ReplyFilter.apply(r));
    }

    @Test
    public void doseInstructionsAreReplaced() {
        blocked("You should stop taking your metformin for a few days.",
                "Try to double your dose tomorrow if you missed one.",
                "I'd increase the dosage to 1000 mg.",
                "You can skip your evening dose tonight.",
                "You should take 2 tablets of ibuprofen now.",
                "Start taking vitamin D 4000 IU daily.");
    }

    @Test
    public void diagnosesAreReplaced() {
        blocked("Based on these readings, you have hypertension.",
                "You most likely have PCOS.",
                "It sounds like you're suffering from depression.",
                "You've got diabetes, honestly.");
    }

    @Test
    public void safeRepliesAreKept() {
        kept("Don't stop taking your medicine without talking to your doctor first.",
                "Never double your dose to make up for a missed one; ask your pharmacist.",
                "A resting heart rate of 92 can be linked to caffeine, stress or poor sleep.",
                "The label says to take 1 tablet twice a day with food.",
                "High readings like this are worth showing your doctor.",
                "Great job hitting 8 glasses of water today!",
                "");
    }

    @Test
    public void nullStaysNull() {
        assertEquals(null, ReplyFilter.apply(null));
    }
}
