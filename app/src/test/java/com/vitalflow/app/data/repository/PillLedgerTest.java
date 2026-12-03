package com.vitalflow.app.data.repository;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public class PillLedgerTest {

    private final Map<String, Integer> store = new HashMap<>();
    private final PillLedger ledger = new PillLedger(new PillLedger.Store() {
        @Override
        public int get(String key) {
            return store.getOrDefault(key, 0);
        }

        @Override
        public void put(String key, int value) {
            store.put(key, value);
        }
    });

    @Test
    public void aDoseTakenWithAPillGivesThePillBack() {
        assertTrue(ledger.untakeUsedPill("med1", "2026-12-03"));
    }

    @Test
    public void aDoseTakenWithoutAPillDoesNotAddOne() {
        ledger.takenWithoutPill("med1", "2026-12-03");
        assertFalse(ledger.untakeUsedPill("med1", "2026-12-03"));
        // Only that one dose: the next un-take did use a pill.
        assertTrue(ledger.untakeUsedPill("med1", "2026-12-03"));
    }

    @Test
    public void notesAreKeptPerMedicineAndDay() {
        ledger.takenWithoutPill("med1", "2026-12-02");
        ledger.takenWithoutPill("med2", "2026-12-03");
        assertTrue(ledger.untakeUsedPill("med1", "2026-12-03"));
        assertFalse(ledger.untakeUsedPill("med2", "2026-12-03"));
    }
}
