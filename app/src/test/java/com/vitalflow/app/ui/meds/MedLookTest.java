package com.vitalflow.app.ui.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

public class MedLookTest {

    @Test
    public void types_readTheStoredNames_anyCase() {
        assertSame(MedForm.PILL, MedForm.of("Pill"));
        assertSame(MedForm.CAPSULE, MedForm.of("capsule"));
        assertSame(MedForm.LIQUID, MedForm.of("Liquid"));
        assertSame(MedForm.INJECTION, MedForm.of("INJECTION"));
    }

    @Test
    public void unknownOrMissingType_isTreatedAsAPill() {
        assertSame(MedForm.PILL, MedForm.of(null));
        assertSame(MedForm.PILL, MedForm.of("Tablet"));
    }

    @Test
    public void storedName_neverChanges() {
        // Saved in the database and in backups; labels on screen may change, these may not.
        assertEquals("Pill", MedForm.PILL.stored);
        assertEquals("Capsule", MedForm.CAPSULE.stored);
        assertEquals("Liquid", MedForm.LIQUID.stored);
        assertEquals("Injection", MedForm.INJECTION.stored);
    }

    @Test
    public void lowStock_atFiveOrFewer() {
        assertEquals(true, MedForm.isLowStock(5));
        assertEquals(true, MedForm.isLowStock(0));
        assertEquals(false, MedForm.isLowStock(6));
    }
}
