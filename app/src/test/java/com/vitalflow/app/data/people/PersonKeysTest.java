package com.vitalflow.app.data.people;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PersonKeysTest {

    @Test
    public void yourDays_keepTheirOldBackupIds() {
        assertEquals("2026-12-27", PersonKeys.docId("", "2026-12-27"));
        assertEquals("", PersonKeys.personOf("2026-12-27"));
        assertEquals("2026-12-27", PersonKeys.dateOf("2026-12-27"));
    }

    @Test
    public void someoneElsesDays_getTheirOwnIds_andComeApartAgain() {
        String id = PersonKeys.docId("p-123", "2026-12-27");
        assertEquals("p-123~2026-12-27", id);
        assertEquals("p-123", PersonKeys.personOf(id));
        assertEquals("2026-12-27", PersonKeys.dateOf(id));
    }

    @Test
    public void aMissingPerson_meansYou() {
        assertEquals("2026-12-27", PersonKeys.docId(null, "2026-12-27"));
    }
}
