package com.vitalflow.app.ui.safety;

import static org.junit.Assert.assertEquals;

import com.vitalflow.app.data.entity.Medication;

import org.junit.Test;

import java.time.LocalDate;
import java.util.List;

public class MedicalIdTextTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 27);

    private static Medication med(String name, String dose, String start, String end) {
        Medication m = new Medication();
        m.setName(name);
        m.setDosage(dose);
        m.setStartDate(start);
        m.setEndDate(end);
        return m;
    }

    @Test
    public void currentMedicinesOnly_withTheirDose_once() {
        List<Medication> meds = List.of(
                med("Metformin", "500 mg", "2026-01-01", null),
                med("Amoxicillin", "250 mg", "2026-11-01", "2026-11-10"),   // ended
                med("Vitamin D", "", "2027-01-05", null),                  // not started
                med("Metformin", "500 mg", "2026-06-01", ""),              // same medicine twice
                med("Atorvastatin", "10 mg", null, null));
        assertEquals(List.of("Metformin 500 mg", "Atorvastatin 10 mg"), MedicalIdText.currentMedicines(meds, TODAY));
    }

    @Test
    public void mapsLinkUsesDotsWhateverTheLanguage() {
        assertEquals("https://maps.google.com/?q=12.97160,77.59460", MedicalIdText.mapsLink(12.9716, 77.5946));
        assertEquals("https://maps.google.com/?q=-33.86880,151.20930", MedicalIdText.mapsLink(-33.8688, 151.2093));
    }
}
