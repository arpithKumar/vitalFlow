package com.vitalflow.app.ui.period;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.PeriodLog;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What the Log symptoms sheet saves, and the symptoms' fixed tags. */
public class PeriodEntryTest {

    @Test
    public void nothingChosenSavesNothing() {
        assertFalse(PeriodEntry.canSave(PeriodEntry.Flow.NOT_CHOSEN, Collections.emptyList()));
        assertNull(PeriodEntry.of("2026-12-01", PeriodEntry.Flow.NOT_CHOSEN, Collections.emptyList()));
    }

    @Test
    public void symptomsAloneAreNotAPeriodDay() {
        PeriodLog log = PeriodEntry.of("2026-12-01", PeriodEntry.Flow.NOT_CHOSEN, Arrays.asList("Cramps", "Fatigue"));
        assertFalse(log.isFlow);
        assertEquals(0, log.flowIntensity);
        assertEquals("Cramps,Fatigue", log.symptoms);
        assertEquals("2026-12-01", log.date);
    }

    @Test
    public void flowLevelsAreSavedAsIntensity() {
        assertEquals(1, PeriodEntry.of("d", PeriodEntry.Flow.LIGHT, Collections.emptyList()).flowIntensity);
        assertEquals(2, PeriodEntry.of("d", PeriodEntry.Flow.MEDIUM, Collections.emptyList()).flowIntensity);
        PeriodLog heavy = PeriodEntry.of("d", PeriodEntry.Flow.HEAVY, Collections.emptyList());
        assertTrue(heavy.isFlow);
        assertEquals(3, heavy.flowIntensity);
        assertEquals("None", heavy.symptoms);
    }

    @Test
    public void noFlowIsAChoiceOfItsOwn() {
        assertTrue(PeriodEntry.canSave(PeriodEntry.Flow.NONE, Collections.emptyList()));
        PeriodLog log = PeriodEntry.of("d", PeriodEntry.Flow.NONE, Collections.emptyList());
        assertFalse(log.isFlow);
        assertEquals(0, log.flowIntensity);
    }

    @Test
    public void editingStartsFromTheSavedFlow() {
        assertEquals(PeriodEntry.Flow.NOT_CHOSEN, PeriodEntry.flowOf(null));
        assertEquals(PeriodEntry.Flow.NONE, PeriodEntry.flowOf(new PeriodLog("d", false, 0, "Cramps")));
        assertEquals(PeriodEntry.Flow.LIGHT, PeriodEntry.flowOf(new PeriodLog("d", true, 1, "None")));
        assertEquals(PeriodEntry.Flow.MEDIUM, PeriodEntry.flowOf(new PeriodLog("d", true, 2, "None")));
        assertEquals(PeriodEntry.Flow.HEAVY, PeriodEntry.flowOf(new PeriodLog("d", true, 5, "None")));
    }

    @Test
    public void savedSymptomsAreReadBack() {
        assertEquals(Arrays.asList("Cramps", "Back Pain"), PeriodEntry.symptomsOf("Cramps, Back Pain"));
        assertTrue(PeriodEntry.symptomsOf("None").isEmpty());
        assertTrue(PeriodEntry.symptomsOf(null).isEmpty());
        assertTrue(PeriodEntry.symptomsOf("").isEmpty());
    }

    @Test
    public void symptomTagsAreTheNamesAlreadySaved() {
        assertEquals(21, PeriodSymptom.values().length);
        Set<String> stored = new HashSet<>();
        for (PeriodSymptom s : PeriodSymptom.values()) assertTrue(stored.add(s.stored));
        assertEquals(PeriodSymptom.BACK_PAIN, PeriodSymptom.of("Back Pain"));
        assertEquals(PeriodSymptom.DIARRHOEA, PeriodSymptom.of("Diarrhea"));
        assertEquals(PeriodSymptom.EXTRA_HAIR, PeriodSymptom.of("Excess Hair Growth"));
        assertNull(PeriodSymptom.of("Something else"));
        assertNull(PeriodSymptom.of(null));
    }

    @Test
    public void symptomsKeepTheirFourGroups() {
        int[] sizes = new int[PeriodSymptom.Group.values().length];
        for (PeriodSymptom s : PeriodSymptom.values()) sizes[s.group.ordinal()]++;
        assertEquals(List.of(6, 5, 4, 6), Arrays.asList(sizes[0], sizes[1], sizes[2], sizes[3]));
    }
}
