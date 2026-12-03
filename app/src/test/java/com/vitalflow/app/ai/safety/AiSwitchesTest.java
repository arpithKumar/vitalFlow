package com.vitalflow.app.ai.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AiSwitchesTest {

    @Test
    public void everythingOnByDefault() {
        AiSwitches s = AiSwitches.DEFAULTS;
        for (AiTask t : AiTask.values()) assertFalse(t.name(), s.isOff(t));
        assertEquals("gemini-3.5-flash-lite", s.fallbackModel);
    }

    @Test
    public void allOffTurnsEveryFeatureOff() {
        AiSwitches s = new AiSwitches(false, "", "x");
        for (AiTask t : AiTask.values()) assertTrue(t.name(), s.isOff(t));
    }

    @Test
    public void singleFeaturesCanBeTurnedOff() {
        AiSwitches s = new AiSwitches(true, " chat , voice_log,unknown ", "x");
        assertTrue(s.isOff(AiTask.CHAT));
        assertTrue(s.isOff(AiTask.VOICE_LOG));
        assertFalse(s.isOff(AiTask.FOOD_PHOTO));
    }

    @Test
    public void blankFallbackModelUsesTheDefault() {
        assertEquals("gemini-3.5-flash-lite", new AiSwitches(true, null, " ").fallbackModel);
    }
}
