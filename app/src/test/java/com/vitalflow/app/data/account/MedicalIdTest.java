package com.vitalflow.app.data.account;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class MedicalIdTest {

    private static final MedicalId.Contact MUM = new MedicalId.Contact("Mum", "+91 98765 44410", "Parent");
    private static final MedicalId.Contact ROHAN = new MedicalId.Contact("Rohan", "+91 99000 00127", "Sibling");

    @Test
    public void savedCardComesBackTheSame() {
        MedicalId id = MedicalId.EMPTY.withContact(MUM).withContact(ROHAN)
                .withBloodType("B+").withAllergies("Penicillin").withConditions("Type 2 diabetes");
        assertEquals(id, MedicalId.fromJson(id.toJson()));
    }

    @Test
    public void nothingSavedOrUnreadableIsAnEmptyCard() {
        assertTrue(MedicalId.fromJson(null).isEmpty());
        assertTrue(MedicalId.fromJson("").isEmpty());
        assertTrue(MedicalId.fromJson("{not json").isEmpty());
        assertTrue(MedicalId.fromJson("[1,2]").isEmpty());
    }

    @Test
    public void atMostThreeContacts() {
        MedicalId id = MedicalId.EMPTY.withContact(MUM).withContact(ROHAN).withContact(MUM);
        assertFalse(id.canAddContact());
        assertEquals(3, id.withContact(ROHAN).contacts().size());
    }

    @Test
    public void contactsWithoutANumberAreDropped() {
        String json = "{\"contacts\":[{\"name\":\"Mum\",\"phone\":\"  \",\"relation\":\"Parent\"},"
                + "{\"name\":\"Rohan\",\"phone\":\"123\"}]}";
        List<MedicalId.Contact> contacts = MedicalId.fromJson(json).contacts();
        assertEquals(1, contacts.size());
        assertEquals("Rohan", contacts.get(0).name());
        assertEquals("Other", contacts.get(0).relation());
    }

    @Test
    public void unknownBloodTypeIsForgotten() {
        assertEquals("", MedicalId.EMPTY.withBloodType("Z-").bloodType());
        assertEquals("AB-", MedicalId.EMPTY.withBloodType("AB-").bloodType());
    }

    @Test
    public void replacingAndRemovingAContact() {
        MedicalId id = MedicalId.EMPTY.withContact(MUM).withContact(ROHAN);
        assertEquals("Dad", id.withContactAt(0, new MedicalId.Contact("Dad", "1", "Parent")).contacts().get(0).name());
        assertEquals(List.of(ROHAN), id.withoutContactAt(0).contacts());
    }

    @Test
    public void textIsTrimmed() {
        assertEquals("Penicillin", MedicalId.EMPTY.withAllergies("  Penicillin \n").allergies());
    }
}
