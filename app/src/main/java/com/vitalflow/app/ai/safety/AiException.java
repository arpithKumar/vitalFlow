package com.vitalflow.app.ai.safety;

import androidx.annotation.Nullable;

import com.vitalflow.app.privacy.AiNotAllowedException;

import java.io.IOException;

/**
 * Why an AI feature gave no result, with a plain message for the person. Raw error text (which can
 * hold server replies) is never shown (docs/AI_SAFETY.md §3, "UX states for every failure").
 */
public class AiException extends Exception {

    public enum Reason {
        /** Turned off remotely by the owner. */
        FEATURE_OFF("This AI feature is paused for now. Everything else works as usual."),
        /** Someone you added is shown: the AI only ever helps with your own health. */
        YOURS_ONLY("The assistant only helps with your own health. Switch back to yourself to use it."),
        /** The model or the safety filters gave no answer. */
        BLOCKED("I can't help with that one. For anything about your health, a doctor or pharmacist can."),
        NOT_FOOD("That doesn't look like food or a drink. Try another photo."),
        NOT_A_LABEL("That doesn't look like a medicine label. Try another photo, or add it by hand."),
        /** A number read by the AI was outside sensible bounds. */
        IMPLAUSIBLE("The AI's estimate didn't look right. Check it and enter it yourself."),
        /** An emergency was spotted before sending; nothing was sent. */
        EMERGENCY("This could be an emergency. Get help now."),
        QUOTA("Your Gemini key has reached its limit for now. Try again later."),
        KEY_REJECTED("Gemini didn't accept your API key or model. Check them in Settings."),
        SERVER("Gemini is busy right now. Try again in a moment."),
        BAD_REPLY("The AI's answer couldn't be read. Try again.");

        final String message;

        Reason(String message) {
            this.message = message;
        }
    }

    public final Reason reason;
    /** Set for {@link Reason#EMERGENCY}. */
    @Nullable public final EmergencyCheck.Kind emergency;

    public AiException(Reason reason) {
        this(reason, null);
    }

    public AiException(Reason reason, @Nullable EmergencyCheck.Kind emergency) {
        super(reason.name());
        this.reason = reason;
        this.emergency = emergency;
    }

    public static AiException fromHttp(int code) {
        if (code == 429) return new AiException(Reason.QUOTA);
        if (code == 400 || code == 401 || code == 403 || code == 404) return new AiException(Reason.KEY_REJECTED);
        return new AiException(Reason.SERVER);
    }

    /** A message to show for any error from an AI call. */
    public static String messageFor(Throwable t) {
        if (t instanceof AiException) return ((AiException) t).reason.message;
        if (t instanceof AiNotAllowedException) return "Turn on AI features in Settings → Privacy & account to use this.";
        if (t instanceof SecurityException && "API_KEY_MISSING".equals(t.getMessage())) {
            return "Add your Gemini API key in Settings to use AI features.";
        }
        if (t instanceof IOException) return "You're offline. Check your connection and try again.";
        return "Something went wrong with the AI. Try again in a moment.";
    }
}
