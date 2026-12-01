package com.vitalflow.app.privacy;

/** An AI call was refused because the user has not agreed to send data to Gemini. Nothing was sent. */
public class AiNotAllowedException extends RuntimeException {
    public AiNotAllowedException() {
        super("AI_NOT_ALLOWED");
    }
}
