package com.vitalflow.app.ai.safety;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** The notices shown with AI-written text (docs/AI_SAFETY.md §4). */
public final class AiNotice {

    /** Under every chat reply. */
    public static final String CHAT = "AI-generated, not medical advice";

    private AiNotice() {
    }

    /** Under the report summary, in the shared text and in the PDF. */
    public static String report(LocalDate start, LocalDate end, Locale locale) {
        DateTimeFormatter f = DateTimeFormatter.ofPattern("d MMM yyyy", locale);
        return "AI-generated from your own logs, " + f.format(start) + " – " + f.format(end)
                + ". Not medical advice.";
    }

    /** First day of a 30-day period that ends today (both days included). */
    public static LocalDate last30DaysStart(LocalDate today) {
        return today.minusDays(29);
    }
}
