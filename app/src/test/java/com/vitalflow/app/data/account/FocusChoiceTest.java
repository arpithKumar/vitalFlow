package com.vitalflow.app.data.account;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FocusChoiceTest {

    @Test
    public void nothingChosenYet_meansEverythingIsOn() {
        FocusChoice choice = FocusChoice.parse(null);
        assertFalse(choice.chosen());
        for (String area : FocusChoice.AREAS) assertTrue(area, choice.has(area));
    }

    @Test
    public void aSavedChoice_turnsOnOnlyThoseAreas() {
        FocusChoice choice = FocusChoice.parse("Medicines,Sleep");
        assertTrue(choice.chosen());
        assertTrue(choice.has(FocusChoice.MEDICINES));
        assertTrue(choice.has(FocusChoice.SLEEP));
        assertFalse(choice.has(FocusChoice.CYCLE));
        assertFalse(choice.has(FocusChoice.STEPS));
    }

    @Test
    public void storedText_keepsTheListOrder_andDropsUnknownNames() {
        FocusChoice choice = FocusChoice.parse("Sleep, Yoga ,Medicines");
        assertEquals("Medicines,Sleep", choice.stored());
    }

    @Test
    public void turningAnAreaOnAndOff_returnsANewChoice() {
        FocusChoice choice = FocusChoice.parse("Medicines");
        FocusChoice more = choice.with(FocusChoice.CYCLE, true);
        assertTrue(more.has(FocusChoice.CYCLE));
        assertFalse(choice.has(FocusChoice.CYCLE));
        assertFalse(more.with(FocusChoice.MEDICINES, false).has(FocusChoice.MEDICINES));
    }

    @Test
    public void anEmptyChoice_isStillAChoice() {
        // Saved with nothing ticked (onboarding needs one, but Settings may turn everything off).
        FocusChoice choice = FocusChoice.parse("");
        assertTrue(choice.chosen());
        assertFalse(choice.has(FocusChoice.MEDICINES));
    }

    @Test
    public void fromLogs_ticksOnlyWhatWasLogged() {
        FocusChoice choice = FocusChoice.fromLogs(true, false, true, false, true, false);
        assertEquals("Medicines,Heart,Sleep", choice.stored());
    }

    @Test
    public void fitness_isAnArea_keptInListOrder() {
        FocusChoice choice = FocusChoice.parse("Fitness,Medicines");
        assertTrue(choice.has(FocusChoice.FITNESS));
        assertEquals("Medicines,Fitness", choice.stored());
        assertTrue(FocusChoice.ALL.has(FocusChoice.FITNESS));
    }

    @Test
    public void newFitnessOffer_onlyForAChoiceMadeBeforeFitness_once() {
        assertTrue(FocusChoice.parse("Medicines,Sleep").offerFitness(false));
        assertFalse(FocusChoice.parse("Medicines,Sleep").offerFitness(true));   // already answered
        assertFalse(FocusChoice.parse("Medicines,Fitness").offerFitness(false)); // already on
        assertFalse(FocusChoice.ALL.offerFitness(false));                        // nothing chosen: everything on
    }
}
