package com.vitalflow.app.data.entity.gemini;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.google.gson.Gson;

import org.junit.Test;

/**
 * Pins the JSON contract of the Gemini {@code generateContent} reply. The keys below are what the
 * REST API sends, so they must not depend on Java field names (R8 renames those in release builds).
 * A blocked, stopped or empty reply has no text: the caller shows a safe message instead of
 * pretending the model answered (docs/AI_SAFETY.md §3).
 */
public class GeminiResponseTest {

    private static GeminiResponse parse(String json) {
        return new Gson().fromJson(json, GeminiResponse.class);
    }

    @Test
    public void realApiReply_returnsTheText() {
        assertEquals("Drink more water.", parse("{\"candidates\":[{\"content\":{\"parts\":"
                + "[{\"text\":\"Drink more water.\"}],\"role\":\"model\"},\"finishReason\":\"STOP\",\"index\":0}],"
                + "\"usageMetadata\":{\"promptTokenCount\":5,\"totalTokenCount\":9}}").replyText());
    }

    @Test
    public void joinsTextPartsAndSkipsThoughts() {
        assertEquals("Drink water.", parse("{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":["
                + "{\"text\":\"thinking...\",\"thought\":true},{\"text\":\"Drink \"},{\"text\":\"water.\"}]}}]}")
                .replyText());
    }

    @Test
    public void cutOffReplyIsStillShown() {
        assertEquals("Sleep is", parse("{\"candidates\":[{\"finishReason\":\"MAX_TOKENS\","
                + "\"content\":{\"parts\":[{\"text\":\"Sleep is\"}]}}]}").replyText());
    }

    @Test
    public void blockedPromptHasNoReply() {
        assertNull(parse("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}").replyText());
    }

    @Test
    public void safetyStoppedOrOtherReasonsHaveNoReply() {
        for (String reason : new String[]{"SAFETY", "RECITATION", "OTHER", "PROHIBITED_CONTENT", "SPII"}) {
            assertNull(reason, parse("{\"candidates\":[{\"finishReason\":\"" + reason + "\","
                    + "\"content\":{\"parts\":[{\"text\":\"partial\"}]}}]}").replyText());
        }
    }

    @Test
    public void emptyRepliesHaveNoReply() {
        assertNull(parse("{}").replyText());
        assertNull(parse("{\"candidates\":[]}").replyText());
        assertNull(parse("{\"candidates\":[{\"finishReason\":\"STOP\"}]}").replyText());
        assertNull(parse("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"  \"}]}}]}").replyText());
    }
}
