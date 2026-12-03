package com.vitalflow.app.ai.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GeminiModelsTest {

    @Test
    public void defaultIsTheConfirmedWorkingModel() {
        assertEquals("gemini-3-flash-preview", GeminiModels.DEFAULT);
        assertEquals(GeminiModels.DEFAULT, GeminiModels.CHOICES[0]);
    }

    @Test
    public void retiredOrUnknownSavedModelsFallBackToTheDefault() {
        for (String m : new String[]{null, "", "gemini-1.5-flash", "gemini-2.5-flash", "gemini-3-pro-preview"}) {
            assertEquals(String.valueOf(m), GeminiModels.DEFAULT, GeminiModels.usable(m));
        }
    }

    @Test
    public void listedModelsAreKept() {
        for (String m : GeminiModels.CHOICES) assertEquals(m, GeminiModels.usable(m));
        assertTrue(GeminiModels.isListed("gemini-3.5-flash-lite"));
    }
}
