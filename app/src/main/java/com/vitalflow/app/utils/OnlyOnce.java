package com.vitalflow.app.utils;

/**
 * Lets a value be acted on once, although LiveData hands its latest value to every new observer: each
 * time a screen's view is rebuilt, the same result arrives again.
 *
 * <p>Values are told apart by identity, so two separate results with equal content both count. Keep it
 * in the ViewModel, which outlives the view.
 */
public final class OnlyOnce<T> {

    private T claimed;

    /** @return true the first time this value is offered; false for null and for a repeat delivery */
    public boolean claim(T value) {
        if (value == null || value == claimed) {
            return false;
        }
        claimed = value;
        return true;
    }
}
