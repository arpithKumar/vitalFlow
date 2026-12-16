package com.vitalflow.app.ui.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class MedFormTest {

    @Test
    public void everyForm_readsBackFromWhatItSaves() {
        for (MedForm f : MedForm.values()) assertEquals(f, MedForm.of(f.stored));
    }

    @Test
    public void storedNames_areFixedAndUnique() {
        Set<String> seen = new HashSet<>();
        for (MedForm f : MedForm.values()) assertTrue(f.stored, seen.add(f.stored));
        // Backups, Excel and the AI read these: never rename.
        assertEquals("Inhaler", MedForm.INHALER.stored);
        assertEquals("Cream", MedForm.CREAM.stored);
        assertEquals("Other", MedForm.OTHER.stored);
    }

    @Test
    public void anyCase_andUnknownFallsBackToPill() {
        assertEquals(MedForm.SPRAY, MedForm.of(" spray "));
        assertEquals(MedForm.PILL, MedForm.of("tablet"));
        assertEquals(MedForm.PILL, MedForm.of(null));
    }

    @Test
    public void creamIsNotCounted_othersAre() {
        assertFalse(MedForm.CREAM.counted());
        for (MedForm f : MedForm.values()) if (f != MedForm.CREAM) assertTrue(f.name(), f.counted());
    }

    @Test
    public void firstFour_areTheCommonOnes() {
        assertTrue(MedForm.PILL.common && MedForm.CAPSULE.common && MedForm.LIQUID.common && MedForm.INJECTION.common);
        assertFalse(MedForm.INHALER.common || MedForm.PATCH.common || MedForm.OTHER.common);
    }

    @Test
    public void storedNamesForTheAi_listEveryForm() {
        String list = MedForm.storedNames();
        for (MedForm f : MedForm.values()) assertTrue(list, list.contains(f.stored));
    }
}
