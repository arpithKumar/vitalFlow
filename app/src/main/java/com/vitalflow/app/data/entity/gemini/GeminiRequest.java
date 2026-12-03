package com.vitalflow.app.data.entity.gemini;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class GeminiRequest {
    @SerializedName("contents")
    private final List<Content> contents;

    // Set by AiPolicy on every call; null fields are left out of the JSON.
    @SerializedName("systemInstruction")
    private Content systemInstruction;

    @SerializedName("generationConfig")
    private JsonObject generationConfig;

    @SerializedName("safetySettings")
    private JsonArray safetySettings;

    public void setSystemInstruction(String text) {
        this.systemInstruction = new Content(null, text);
    }

    public void setGenerationConfig(JsonObject generationConfig) {
        this.generationConfig = generationConfig;
    }

    public void setSafetySettings(JsonArray safetySettings) {
        this.safetySettings = safetySettings;
    }

    public GeminiRequest(String prompt) {
        this.contents = Collections.singletonList(new Content("user", prompt));
    }

    public GeminiRequest(String prompt, String base64Image, String mimeType) {
        this.contents = Collections.singletonList(new Content("user", prompt, base64Image, mimeType));
    }

    private static class Content {
        @SerializedName("role")
        private final String role;

        @SerializedName("parts")
        private final List<Part> parts;

        // Text Only
        public Content(String role, String text) {
            this.role = role;
            this.parts = Collections.singletonList(new Part(text));
        }

        // Text + Image
        public Content(String role, String text, String base64Image, String mimeType) {
            this.role = role;
            this.parts = new ArrayList<>();
            if (text != null && !text.isEmpty()) {
                this.parts.add(new Part(text));
            }

            this.parts.add(new Part(new InlineData(mimeType, base64Image)));
        }
    }

    private static class Part {
        @SerializedName("text")
        private String text;

        @SerializedName("inline_data")
        private InlineData inline_data;

        public Part(String text) {
            this.text = text;
        }

        public Part(InlineData inlineData) {
            this.inline_data = inlineData;
        }
    }

    private static class InlineData {
        @SerializedName("mime_type")
        private final String mime_type;
        @SerializedName("data")
        private final String data;

        public InlineData(String mime_type, String data) {
            this.mime_type = mime_type;
            this.data = data;
        }
    }
}
