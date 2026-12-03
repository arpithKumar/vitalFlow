package com.vitalflow.app.ai.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

import java.util.Map;

public class AiFeedbackTest {

    @Test
    public void ratingHoldsNoMessageText() {
        Map<String, Object> d = AiFeedback.document(AiTask.CHAT, AiFeedback.Rating.UP, null, null, "gemini-3-flash-preview");
        assertEquals("chat", d.get("feature"));
        assertEquals("up", d.get("rating"));
        assertEquals("gemini-3-flash-preview", d.get("model"));
        assertEquals(AiPolicy.VERSION, d.get("policyVersion"));
        assertFalse(d.containsKey("reply"));
        assertFalse(d.containsKey("reason"));
    }

    @Test
    public void reportKeepsTheReplyOnlyWhenIncluded() {
        Map<String, Object> d = AiFeedback.document(AiTask.CHAT, AiFeedback.Rating.REPORT, "harmful", "Take 2 tablets", "m");
        assertEquals("report", d.get("rating"));
        assertEquals("harmful", d.get("reason"));
        assertEquals("Take 2 tablets", d.get("reply"));
        assertFalse(AiFeedback.document(AiTask.CHAT, AiFeedback.Rating.REPORT, "harmful", null, "m").containsKey("reply"));
    }
}
