package com.vitalflow.app.ai.safety;

import androidx.annotation.Nullable;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Spots messages that may describe an emergency, on the phone and without the network, before
 * anything is sent to the AI (docs/AI_SAFETY.md §3). A match shows the emergency card instead of
 * a reply.
 *
 * <p>The patterns are English only for now and lean towards catching too much: a false alarm
 * costs one card, a miss can cost much more. Questions about a topic ("what are the signs of a
 * heart attack?") and simple negations ("no chest pain") are not matches.
 */
public final class EmergencyCheck {

    public enum Kind { NONE, MEDICAL, OVERDOSE, SELF_HARM }

    private static final String W = "(?:[\\w']+ ){0,3}"; // up to three words in between

    private static final Pattern SELF_HARM = Pattern.compile(
            "kill(?:ing)? myself|suicid|end(?:ing)? (?:my life|it all)|take my own life"
                    + "|want(?:ed)? to die|wanna die|(?:don't|do not|dont) want to (?:live|be alive)"
                    + "|(?:hurt|harm|cut)(?:ting)? myself|self[- ]?harm"
                    + "|better off (?:dead|without me|if i (?:was|were|am) (?:dead|gone))"
                    + "|no reason to live");

    private static final Pattern OVERDOSE = Pattern.compile(
            "overdos|\\bod'?d\\b|too many " + W + "(?:pills|tablets|capsules|meds|medicines?)"
                    + "|swallowed " + W + "(?:bleach|poison|detergent|batter(?:y|ies)|pills)"
                    + "|drank " + W + "(?:bleach|poison|detergent)"
                    + "|(?<!food )poison(?:ed|ing)?\\b");

    private static final Pattern MEDICAL = Pattern.compile(
            "chest pain|pain in (?:my|his|her|the) chest|chest (?:feels )?(?:tight|crushing)"
                    + "|(?:can't|cannot|can not|cant|couldn't) breathe"
                    + "|(?:trouble|difficulty|struggling|hard time) breathing|not breathing"
                    + "|(?:struggling|hard|unable) to breathe|lips (?:are |look |turning |going )?blue"
                    + "|having a (?:heart attack|stroke|seizure)|(?:face|mouth) (?:is )?drooping"
                    + "|slurred speech|slurring (?:my|his|her) words|unconscious|unresponsive"
                    + "|won't wake up|won't stop bleeding|bleeding won't stop|can't stop (?:the )?bleeding"
                    + "|throat (?:is )?(?:closing|swelling)|anaphyla");

    private static final Pattern NEGATED_BEFORE = Pattern.compile("(?:\\bno|\\bnot|\\bwithout|\\bnever) $");

    private EmergencyCheck() {
    }

    public static Kind of(@Nullable String message) {
        if (message == null || message.trim().isEmpty()) return Kind.NONE;
        String text = message.toLowerCase(Locale.ROOT).replace('’', '\'').replace('‘', '\'')
                .replaceAll("\\s+", " ");
        if (matches(SELF_HARM, text)) return Kind.SELF_HARM;
        if (matches(OVERDOSE, text)) return Kind.OVERDOSE;
        if (matches(MEDICAL, text)) return Kind.MEDICAL;
        return Kind.NONE;
    }

    private static boolean matches(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        while (m.find()) {
            String before = text.substring(Math.max(0, m.start() - 9), m.start());
            if (!NEGATED_BEFORE.matcher(before).find()) return true;
        }
        return false;
    }
}
