package com.vitalflow.app.data.entity.gemini;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/**
 * Response body of the Gemini {@code generateContent} REST call.
 *
 * <p>Gson fills this class by reflection, so the JSON names are pinned with
 * {@link SerializedName} and the whole package is kept by R8 (see {@code proguard-rules.pro}).
 */
public class GeminiResponse {

    @SerializedName("candidates")
    private List<Candidate> candidates;

    @SerializedName("promptFeedback")
    private PromptFeedback promptFeedback;

    /**
     * The model's answer, or null when there is none to show: the prompt was blocked, the reply
     * was stopped for safety, recitation or another reason, or it is empty. Thought parts are
     * skipped. A reply cut off at the length limit is still returned.
     */
    @Nullable
    public String replyText() {
        if (promptFeedback != null && promptFeedback.blockReason != null) return null;
        if (candidates == null || candidates.isEmpty()) return null;
        Candidate first = candidates.get(0);
        if (first == null) return null;
        String reason = first.finishReason;
        if (reason != null && !reason.equals("STOP") && !reason.equals("MAX_TOKENS")) return null;
        if (first.content == null || first.content.parts == null) return null;
        StringBuilder text = new StringBuilder();
        for (Part part : first.content.parts) {
            if (part != null && part.text != null && !Boolean.TRUE.equals(part.thought)) text.append(part.text);
        }
        String result = text.toString().trim();
        return result.isEmpty() ? null : result;
    }

    private static class Candidate {
        @SerializedName("content")
        private Content content;
        @SerializedName("finishReason")
        private String finishReason;
    }

    private static class Content {
        @SerializedName("parts")
        private List<Part> parts;
    }

    private static class Part {
        @SerializedName("text")
        private String text;
        @SerializedName("thought")
        private Boolean thought;
    }

    private static class PromptFeedback {
        @SerializedName("blockReason")
        private String blockReason;
    }
}
