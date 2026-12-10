package com.vitalflow.app.utils;


/**
 * Dates, times and numbers put into a sentence keep their own direction. Without this, a date in
 * the phone's format inside a sentence of the other direction (an English sentence with an Arabic
 * date, or the reverse) is scrambled: "Next: 2026/12/14" became "Next: 142026/12/".
 */
public final class Bidi {

    private Bidi() {
    }

    /**
     * A date, time or number: one left-to-right unit, whatever surrounds it. Some locales' date
     * formats carry their own direction marks (Arabic adds right-to-left marks between the parts),
     * which reorder the digits inside an English sentence, so those are dropped first.
     */
    public static String wrap(String text) {
        String plain = text.replaceAll("[\u200E\u200F\u061C]", "");
        return "\u2066" + plain + "\u2069"; // left-to-right isolate … pop directional isolate
    }
}
