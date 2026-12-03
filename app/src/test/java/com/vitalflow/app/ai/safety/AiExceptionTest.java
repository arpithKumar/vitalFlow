package com.vitalflow.app.ai.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import com.vitalflow.app.privacy.AiNotAllowedException;

import org.junit.Test;

import java.io.IOException;

public class AiExceptionTest {

    @Test
    public void everyReasonHasAPlainMessage() {
        for (AiException.Reason r : AiException.Reason.values()) {
            String m = AiException.messageFor(new AiException(r));
            assertFalse(r.name(), m.isEmpty());
            assertFalse(r.name(), m.contains("Exception"));
        }
    }

    @Test
    public void otherErrorsNeverShowRawText() {
        assertEquals("Turn on AI features in Settings → Privacy & account to use this.",
                AiException.messageFor(new AiNotAllowedException()));
        assertEquals("Add your Gemini API key in Settings to use AI features.",
                AiException.messageFor(new SecurityException("API_KEY_MISSING")));
        assertEquals("You're offline. Check your connection and try again.",
                AiException.messageFor(new IOException("Unable to resolve host")));
        assertEquals("Something went wrong with the AI. Try again in a moment.",
                AiException.messageFor(new RuntimeException("Error 500: {raw json}")));
    }

    @Test
    public void httpCodesMapToReasons() {
        assertEquals(AiException.Reason.QUOTA, AiException.fromHttp(429).reason);
        assertEquals(AiException.Reason.KEY_REJECTED, AiException.fromHttp(400).reason);
        assertEquals(AiException.Reason.KEY_REJECTED, AiException.fromHttp(403).reason);
        assertEquals(AiException.Reason.SERVER, AiException.fromHttp(503).reason);
    }
}
