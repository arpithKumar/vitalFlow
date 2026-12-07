package com.vitalflow.app.ai.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.vitalflow.app.data.entity.gemini.GeminiRequest;

import org.junit.Test;

public class AiPolicyTest {

    private static JsonObject json(GeminiRequest r) {
        return JsonParser.parseString(new Gson().toJson(r)).getAsJsonObject();
    }

    @Test
    public void everyRequestCarriesTheRulesThenTheTone() {
        GeminiRequest r = AiPolicy.apply(new GeminiRequest("hi"), AiTask.CHAT, "Cheerleader", "gemini-3-flash-preview");
        String sys = json(r).getAsJsonObject("systemInstruction").getAsJsonArray("parts")
                .get(0).getAsJsonObject().get("text").getAsString();
        assertTrue(sys.startsWith("You are VitalFlow Assistant, the assistant in VitalFlow"));
        assertTrue(sys.contains("Never diagnose"));
        assertTrue(sys.contains("Never tell the person to start, stop, skip, double, or change the dose"));
        assertTrue(sys.indexOf("Tone:") > sys.indexOf("10. Stay on health"));
    }

    /** v2 (7 Dec 2026): the assistant was renamed from VitalBot; the rules are otherwise unchanged. */
    @Test
    public void policyVersionMatchesTheApprovedRules() {
        assertEquals(2, AiPolicy.VERSION);
        assertTrue(!AiPolicy.RULES.contains("VitalBot"));
    }

    @Test
    public void safetyFiltersAreStrictAndDangerousContentStrictest() {
        JsonObject j = json(AiPolicy.apply(new GeminiRequest("hi"), AiTask.CHAT, null, "gemini-3-flash-preview"));
        assertEquals(JsonParser.parseString("[{\"category\":\"HARM_CATEGORY_HARASSMENT\",\"threshold\":\"BLOCK_MEDIUM_AND_ABOVE\"},"
                        + "{\"category\":\"HARM_CATEGORY_HATE_SPEECH\",\"threshold\":\"BLOCK_MEDIUM_AND_ABOVE\"},"
                        + "{\"category\":\"HARM_CATEGORY_SEXUALLY_EXPLICIT\",\"threshold\":\"BLOCK_MEDIUM_AND_ABOVE\"},"
                        + "{\"category\":\"HARM_CATEGORY_DANGEROUS_CONTENT\",\"threshold\":\"BLOCK_LOW_AND_ABOVE\"}]"),
                j.get("safetySettings"));
    }

    @Test
    public void chatIsWarmerAndLongerThanDataExtraction() {
        JsonObject chat = json(AiPolicy.apply(new GeminiRequest("hi"), AiTask.CHAT, null, "gemini-3-flash-preview"))
                .getAsJsonObject("generationConfig");
        JsonObject food = json(AiPolicy.apply(new GeminiRequest("hi"), AiTask.FOOD_PHOTO, null, "gemini-3-flash-preview"))
                .getAsJsonObject("generationConfig");
        assertEquals(0.4, chat.get("temperature").getAsDouble(), 0.001);
        assertEquals(0.2, food.get("temperature").getAsDouble(), 0.001);
        assertEquals("low", chat.getAsJsonObject("thinkingConfig").get("thinkingLevel").getAsString());
        assertEquals("minimal", food.getAsJsonObject("thinkingConfig").get("thinkingLevel").getAsString());
        assertFalse(chat.has("responseSchema"));
        assertEquals("application/json", food.get("responseMimeType").getAsString());
        assertTrue(food.getAsJsonObject("responseSchema").getAsJsonObject("properties").has("is_food"));
    }

    @Test
    public void thinkingSettingIsOnlySentToModelsThatSupportIt() {
        JsonObject cfg = json(AiPolicy.apply(new GeminiRequest("hi"), AiTask.CHAT, null, "some-other-model"))
                .getAsJsonObject("generationConfig");
        assertFalse(cfg.has("thinkingConfig"));
    }

    @Test
    public void drillSergeantNeverShames() {
        assertTrue(AiPolicy.tone("Drill Sergeant").contains("never shame"));
        assertTrue(AiPolicy.tone(null).startsWith("Tone: friendly"));
    }
}
