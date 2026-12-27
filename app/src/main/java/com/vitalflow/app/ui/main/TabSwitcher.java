package com.vitalflow.app.ui.main;

import androidx.annotation.IdRes;
import androidx.fragment.app.Fragment;

/**
 * Opens one of the four main tabs exactly as the bottom bar does, so a shortcut on a screen
 * (Home's "Up next" opens Meds) leaves the bar, Back and each tab's state as a tap on the bar would.
 */
public interface TabSwitcher {

    void openTab(@IdRes int tabId);

    /** Opens the tab, then its main (or second) dock action, as if the button was tapped (Add for Mum). */
    default void openTabAndAct(@IdRes int tabId, boolean secondary) {
        openTab(tabId);
    }

    /** Opens the tab from a screen inside the main activity; does nothing elsewhere. */
    static void open(Fragment from, @IdRes int tabId) {
        if (from.getActivity() instanceof TabSwitcher) ((TabSwitcher) from.getActivity()).openTab(tabId);
    }

    static void openAndAct(Fragment from, @IdRes int tabId) {
        if (from.getActivity() instanceof TabSwitcher) ((TabSwitcher) from.getActivity()).openTabAndAct(tabId, false);
    }
}
