package com.vitalflow.app.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.account.FocusChoice;

import org.junit.Test;

import java.util.Set;

public class FocusRemindersTest {

    @Test
    public void nothingChosen_keepsEveryReminder() {
        for (HealthReminders.Slot slot : HealthReminders.Slot.values()) {
            assertTrue(slot.name(), FocusReminders.allowed(slot, FocusChoice.ALL));
        }
        assertTrue(FocusReminders.doseRemindersOn(FocusChoice.ALL, ""));
    }

    @Test
    public void eachReminder_followsItsArea() {
        FocusChoice choice = FocusChoice.parse("Medicines,Sleep");
        assertFalse(FocusReminders.allowed(HealthReminders.Slot.CYCLE, choice));
        assertTrue(FocusReminders.allowed(HealthReminders.Slot.DOSES, choice));
        assertFalse(FocusReminders.allowed(HealthReminders.Slot.READINGS, choice));
        assertTrue(FocusReminders.allowed(HealthReminders.Slot.SLEEP, choice));
    }

    @Test
    public void readingCheckIns_needHeartOrWeight_andOnlyAskForThoseTypes() {
        FocusChoice weightOnly = FocusChoice.parse("Weight");
        assertTrue(FocusReminders.allowed(HealthReminders.Slot.READINGS, weightOnly));
        assertEquals(Set.of("Weight"),
                FocusReminders.readingTypes(Set.of("Weight", "Blood Pressure"), weightOnly));
        assertEquals(Set.of("Blood Pressure"),
                FocusReminders.readingTypes(Set.of("Weight", "Blood Pressure"), FocusChoice.parse("Heart")));
    }

    @Test
    public void medicinesOff_silencesYourDoses_notYourFamilys() {
        FocusChoice noMeds = FocusChoice.parse("Cycle");
        assertFalse(FocusReminders.doseRemindersOn(noMeds, ""));
        assertTrue(FocusReminders.doseRemindersOn(noMeds, "p-mum"));
    }
}
