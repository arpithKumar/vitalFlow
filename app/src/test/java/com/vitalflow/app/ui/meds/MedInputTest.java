package com.vitalflow.app.ui.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class MedInputTest {

    @Test
    public void quantity_emptyMeansTheUsual30() {
        assertEquals(Integer.valueOf(30), MedInput.quantity(""));
        assertEquals(Integer.valueOf(30), MedInput.quantity("   "));
    }

    @Test
    public void quantity_wholeNumbersFromZero() {
        assertEquals(Integer.valueOf(0), MedInput.quantity("0"));
        assertEquals(Integer.valueOf(45), MedInput.quantity(" 45 "));
    }

    @Test
    public void quantity_anythingElseIsRejected() {
        assertNull(MedInput.quantity("-3"));
        assertNull(MedInput.quantity("2.5"));
        assertNull(MedInput.quantity("ten"));
        assertNull(MedInput.quantity("99999999999"));
    }

    @Test
    public void endDate_mayBeOpenOrOnOrAfterTheStart() {
        LocalDate start = LocalDate.of(2026, 12, 4);
        assertTrue(MedInput.datesInOrder(start, null));
        assertTrue(MedInput.datesInOrder(start, start));
        assertTrue(MedInput.datesInOrder(start, start.plusDays(1)));
        assertFalse(MedInput.datesInOrder(start, start.minusDays(1)));
    }
}
