package com.vitalflow.app.ai.safety;

import androidx.annotation.Nullable;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks what the AI wrote before it is shown, without relying on the model
 * (docs/AI_SAFETY.md §3). A reply that tells the person to start, stop, skip or change a medicine,
 * or that states a diagnosis, is replaced whole with {@link #SAFE_REPLACEMENT}.
 *
 * <p>Warnings in the other direction ("don't stop taking it without your doctor") are kept, and so
 * is repeating a label ("the label says to take 1 tablet").
 */
public final class ReplyFilter {

    public static final String SAFE_REPLACEMENT =
            "I can't advise on that. Your doctor or pharmacist can help with medicines and diagnoses.";

    private static final String CONDITIONS = "(?:diabetes|hypertension|high blood pressure|depression"
            + "|an? anxiety disorder|anxiety|cancer|pcos|endometriosis|hypothyroidism|hyperthyroidism"
            + "|a thyroid (?:problem|condition|disorder)|an?(?:a|ae)mia|asthma|an? arrhythmia"
            + "|atrial fibrillation|afib|heart disease|an? (?:infection|uti)|covid|sleep apnea"
            + "|an eating disorder|anorexia|bulimia|adhd|bipolar|insomnia)";

    private static final String HEDGE = "(?:most likely |probably |likely |definitely |clearly |certainly )?";

    private static final Pattern DOSE = Pattern.compile(
            "(?:stop|start|quit|resume) taking"
                    + "|(?:increase|decrease|double|halve|reduce|lower|raise|adjust|change) (?:your|the) (?:dose|dosage)"
                    + "|skip (?:your|the|a|this|tonight's|today's) (?:\\w+ )?(?:dose|pill|tablet)"
                    + "|(?:you should|you can|you could|try to|i'd|i would|i recommend you) (?:\\w+ ){0,2}"
                    + "(?:take|increase|decrease|double|stop|skip|cut) \\d+ ?(?:mg|mcg|g|ml|iu|units?|tablets?|pills?|capsules?)"
                    + "|(?:i'd|i would) (?:increase|decrease|double|halve|reduce|lower|raise) the (?:dose|dosage)");

    private static final Pattern DIAGNOSIS = Pattern.compile(
            "(?:you|you've|you have|you're|you are) " + HEDGE
                    + "(?:have |got |suffering from |been diagnosed with |showing signs of )" + CONDITIONS + "\\b"
                    + "|(?:you|you've) " + HEDGE + "got " + CONDITIONS + "\\b"
                    + "|my diagnosis is|i (?:can )?diagnose");

    private static final Pattern NEGATED_BEFORE =
            Pattern.compile("(?:\\bdon't|\\bdo not|\\bnever|\\bnot|\\bwithout|\\bavoid|\\bwon't) (?:\\w+ )?$");

    private ReplyFilter() {
    }

    /** The reply to show: the original, or {@link #SAFE_REPLACEMENT} when it breaks the rules. */
    @Nullable
    public static String apply(@Nullable String reply) {
        if (reply == null) return null;
        String text = reply.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("\\s+", " ");
        return matches(DOSE, text) || matches(DIAGNOSIS, text) ? SAFE_REPLACEMENT : reply;
    }

    private static boolean matches(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        while (m.find()) {
            String before = text.substring(Math.max(0, m.start() - 20), m.start());
            if (!NEGATED_BEFORE.matcher(before).find()) return true;
        }
        return false;
    }
}
