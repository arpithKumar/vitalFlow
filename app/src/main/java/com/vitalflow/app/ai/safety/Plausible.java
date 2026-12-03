package com.vitalflow.app.ai.safety;

/**
 * Bounds for numbers the AI reads from photos or speech, checked before they are shown or saved
 * (docs/AI_SAFETY.md §3). A value outside is dropped and the person is asked to check it.
 */
public final class Plausible {

    private Plausible() {
    }

    /** One food item. */
    public static boolean calories(int kcal) {
        return kcal >= 0 && kcal <= 5000;
    }

    /** One drink. */
    public static boolean waterMl(int ml) {
        return ml >= 1 && ml <= 3000;
    }

    public static boolean dosesPerDay(int doses) {
        return doses >= 1 && doses <= 12;
    }
}
