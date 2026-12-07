package com.vitalflow.app.ui.main;

/**
 * The dock and bottom bar float over the screen and step aside while scrolling. Anything shown
 * at the bottom that must stay reachable (an Undo message) brings them back first and sits above
 * them, so they never cover it.
 */
public interface FloatingBars {

    /** Puts the dock and bar back on screen at once (no animation). */
    void showBarsNow();
}
