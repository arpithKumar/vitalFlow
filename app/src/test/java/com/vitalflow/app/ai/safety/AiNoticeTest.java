package com.vitalflow.app.ai.safety;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Locale;

public class AiNoticeTest {

    @Test
    public void reportNoticeNamesThePeriod() {
        assertEquals("AI-generated from your own logs, 4 Nov 2026 – 3 Dec 2026. Not medical advice.",
                AiNotice.report(LocalDate.of(2026, 11, 4), LocalDate.of(2026, 12, 3), Locale.UK));
    }

    @Test
    public void last30DaysEndsToday() {
        assertEquals(LocalDate.of(2026, 11, 4), AiNotice.last30DaysStart(LocalDate.of(2026, 12, 3)));
    }
}
