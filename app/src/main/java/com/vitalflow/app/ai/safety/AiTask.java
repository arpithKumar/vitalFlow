package com.vitalflow.app.ai.safety;

import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * Every AI feature, with its model settings (docs/AI_SAFETY.md §2) and the key the remote off
 * switch uses for it. Features that return data get a JSON response schema, so the reply has a
 * fixed shape; the others return text that passes through {@link ReplyFilter}.
 */
public enum AiTask {
    CHAT("chat", 0.4, 2048, "low", null),
    DAILY_TIP("daily_tip", 0.4, 1024, "low", null),
    REPORT_SUMMARY("report_summary", 0.4, 4096, "low", null),
    HEALTH_PLAN("health_plan", 0.2, 4096, "low", Schemas.healthPlan()),
    FOOD_PHOTO("food_photo", 0.2, 1024, "minimal", Schemas.food()),
    LABEL_SCAN("label_scan", 0.2, 1024, "minimal", Schemas.label()),
    VOICE_LOG("voice_log", 0.2, 1024, "minimal", Schemas.voice()),
    INTERACTION_CHECK("interaction_check", 0.2, 1024, "low", Schemas.interaction()),
    /** The Fitness coach line: one short line on your training week, made when tapped. */
    FITNESS_COACH("fitness_coach", 0.4, 1024, "low", null);

    /** Name used by the remote off switch ({@code ai_off_features}). */
    public final String key;
    public final double temperature;
    /** Includes the model's thinking, which counts against this limit on Gemini 3 models. */
    public final int maxOutputTokens;
    public final String thinkingLevel;
    @Nullable private final JsonObject schema;

    AiTask(String key, double temperature, int maxOutputTokens, String thinkingLevel, @Nullable JsonObject schema) {
        this.key = key;
        this.temperature = temperature;
        this.maxOutputTokens = maxOutputTokens;
        this.thinkingLevel = thinkingLevel;
        this.schema = schema;
    }

    /**
     * True when the person asked for this; false for what a screen fetches on its own when it
     * opens (daily tip, cycle plan, report summary). Only the first says "you're offline".
     */
    public boolean isStartedByUser() {
        return this != DAILY_TIP && this != HEALTH_PLAN && this != REPORT_SUMMARY;
    }

    /** True when the reply is free text shown to the person (and so is filtered). */
    public boolean isFreeText() {
        return schema == null;
    }

    /** A fresh copy of the JSON schema, or null for free-text features. */
    @Nullable
    public JsonObject schema() {
        return schema == null ? null : schema.deepCopy();
    }

    /** OpenAPI-style schemas in the form the Gemini REST API takes. */
    private static final class Schemas {

        static JsonObject food() {
            return object(new String[]{"is_food", "food_name", "calories", "macros"},
                    "is_food", type("BOOLEAN"), "food_name", type("STRING"),
                    "calories", type("INTEGER"), "macros", type("STRING"));
        }

        /** Every medicine on the label or prescription. Forms are MedForm's saved names. */
        static JsonObject label() {
            JsonObject medicine = object(new String[]{"name", "dosage", "frequency", "type"},
                    "name", type("STRING"), "dosage", type("STRING"), "frequency", type("INTEGER"),
                    "type", oneOf("Pill", "Capsule", "Liquid", "Injection", "Inhaler", "Drops", "Spray",
                            "Cream", "Patch", "Sachet", "Other"));
            return object(new String[]{"is_medicine_label", "medicines"},
                    "is_medicine_label", type("BOOLEAN"), "medicines", array(medicine));
        }

        static JsonObject voice() {
            JsonObject item = object(new String[]{"action"},
                    "action", oneOf("WATER", "FOOD", "MEDICATION", "MOOD", "VITAL", "PERIOD", "QUESTION"),
                    "amount_ml", type("INTEGER"), "food_name", type("STRING"),
                    "calories", type("INTEGER"), "macros", type("STRING"),
                    "med_id", type("STRING"), "med_name", type("STRING"), "mood", type("INTEGER"),
                    "vital_type", oneOf("HEART_RATE", "BLOOD_PRESSURE", "SPO2", "WEIGHT"),
                    "value1", type("NUMBER"), "value2", type("NUMBER"), "question", type("STRING"));
            return array(item);
        }

        static JsonObject interaction() {
            return object(new String[]{"possible_interaction", "note"},
                    "possible_interaction", type("BOOLEAN"), "note", type("STRING"));
        }

        static JsonObject healthPlan() {
            JsonObject exercise = object(new String[]{"name", "category", "duration", "steps"},
                    "name", type("STRING"), "category", type("STRING"), "duration", type("STRING"),
                    "steps", array(type("STRING")));
            JsonObject nutrition = object(new String[]{"eat", "avoid"},
                    "eat", array(type("STRING")), "avoid", array(type("STRING")));
            return object(new String[]{"daySummary", "workout", "nutrition", "reliefTips"},
                    "daySummary", type("STRING"), "workout", array(exercise),
                    "nutrition", nutrition, "reliefTips", array(type("STRING")));
        }

        private static JsonObject type(String type) {
            JsonObject o = new JsonObject();
            o.addProperty("type", type);
            return o;
        }

        private static JsonObject oneOf(String... values) {
            JsonObject o = type("STRING");
            JsonArray list = new JsonArray();
            for (String v : values) list.add(v);
            o.add("enum", list);
            return o;
        }

        private static JsonObject array(JsonObject items) {
            JsonObject o = type("ARRAY");
            o.add("items", items);
            return o;
        }

        private static JsonObject object(String[] required, Object... nameThenSchema) {
            JsonObject properties = new JsonObject();
            for (int i = 0; i < nameThenSchema.length; i += 2) {
                properties.add((String) nameThenSchema[i], (JsonObject) nameThenSchema[i + 1]);
            }
            JsonArray req = new JsonArray();
            for (String r : required) req.add(r);
            JsonObject o = type("OBJECT");
            o.add("properties", properties);
            o.add("required", req);
            return o;
        }
    }
}
