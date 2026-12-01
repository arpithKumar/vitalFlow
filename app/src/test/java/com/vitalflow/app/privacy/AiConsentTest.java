package com.vitalflow.app.privacy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Whether health data may be sent to Gemini, and when to ask. */
public class AiConsentTest {

    @Test
    public void parse_nothingStored_unknown() {
        assertEquals(AiConsent.State.UNKNOWN, AiConsent.parse(null));
        assertEquals(AiConsent.State.UNKNOWN, AiConsent.parse("garbage"));
    }

    @Test
    public void parse_storedChoices() {
        assertEquals(AiConsent.State.ALLOWED, AiConsent.parse("ALLOWED"));
        assertEquals(AiConsent.State.DECLINED, AiConsent.parse("DECLINED"));
    }

    @Test
    public void allows_onlyAnExplicitYes() {
        assertTrue(AiConsent.allows(AiConsent.State.ALLOWED));
        assertFalse(AiConsent.allows(AiConsent.State.UNKNOWN));
        assertFalse(AiConsent.allows(AiConsent.State.DECLINED));
    }

    @Test
    public void askOnStart_notAskedYetAndAKeyIsSet_ask() {
        assertTrue(AiConsent.askOnStart(AiConsent.State.UNKNOWN, true));
    }

    @Test
    public void askOnStart_noKey_dontAsk() {
        // Without a key nothing can be sent; ask when the key is added instead.
        assertFalse(AiConsent.askOnStart(AiConsent.State.UNKNOWN, false));
    }

    @Test
    public void askOnStart_alreadyAnswered_dontAsk() {
        // "Not now" is respected: the sheet comes back only when the user taps an AI feature.
        assertFalse(AiConsent.askOnStart(AiConsent.State.DECLINED, true));
        assertFalse(AiConsent.askOnStart(AiConsent.State.ALLOWED, true));
    }
}
