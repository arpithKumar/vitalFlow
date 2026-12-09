package com.vitalflow.app.ui.profile;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Coach personalities keep the names saved since the first version (the AI's tone reads them). */
public class CoachPersonaTest {

    @Test
    public void storedNamesAreTheOriginalOnes() {
        assertEquals("Standard Coach", CoachPersona.STANDARD.stored);
        assertEquals("Zen Master 🧘‍♀️", CoachPersona.ZEN.stored);
        assertEquals("Cheerleader 📣", CoachPersona.CHEERLEADER.stored);
        assertEquals("Drill Sergeant 🪖", CoachPersona.DRILL_SERGEANT.stored);
    }

    @Test
    public void savedNameIsReadBack() {
        assertEquals(CoachPersona.ZEN, CoachPersona.of("Zen Master 🧘‍♀️"));
        assertEquals("matched like the AI's tone, by name", CoachPersona.DRILL_SERGEANT, CoachPersona.of("Drill Sergeant"));
        assertEquals(CoachPersona.STANDARD, CoachPersona.of(null));
        assertEquals(CoachPersona.STANDARD, CoachPersona.of("Something else"));
    }
}
