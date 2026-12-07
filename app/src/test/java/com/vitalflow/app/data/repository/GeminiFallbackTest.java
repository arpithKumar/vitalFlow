package com.vitalflow.app.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import com.vitalflow.app.ai.safety.AiException;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** One retry on the fallback model when the chosen one is missing, busy or out of quota. */
public class GeminiFallbackTest {

    private final List<String> called = new ArrayList<>();

    @Test
    public void firstModelAnswers_noRetry() throws Exception {
        String reply = GeminiRepository.withFallback("main", "spare", model -> {
            called.add(model);
            return "hello";
        });
        assertEquals("hello", reply);
        assertEquals(List.of("main"), called);
    }

    @Test
    public void quotaOnTheFirst_theFallbackAnswers() throws Exception {
        String reply = GeminiRepository.withFallback("main", "spare", model -> {
            called.add(model);
            if (model.equals("main")) throw new GeminiRepository.FallbackNeeded(429);
            return "from spare";
        });
        assertEquals("from spare", reply);
        assertEquals(List.of("main", "spare"), called);
    }

    @Test
    public void bothFail_theFallbacksErrorIsReported_onlyOneRetry() {
        AiException e = assertThrows(AiException.class, () -> GeminiRepository.withFallback("main", "spare", model -> {
            called.add(model);
            throw new GeminiRepository.FallbackNeeded(model.equals("main") ? 404 : 429);
        }));
        assertEquals(AiException.Reason.QUOTA, e.reason);
        assertEquals(List.of("main", "spare"), called);
    }

    @Test
    public void emptyOrBlockedReply_isBlocked() {
        AiException e = assertThrows(AiException.class,
                () -> GeminiRepository.withFallback("main", "spare", model -> null));
        assertEquals(AiException.Reason.BLOCKED, e.reason);
    }

    @Test
    public void otherErrors_areNotRetried() {
        assertThrows(AiException.class, () -> GeminiRepository.withFallback("main", "spare", model -> {
            called.add(model);
            throw AiException.fromHttp(401);
        }));
        assertEquals(List.of("main"), called);
    }
}
