package com.vitalflow.app.ui.main;

/**
 * Implemented by a tab screen that puts its main action in the dock (Lumen §9.6): Meds ("Add
 * medication" + scan), Vitals ("Log vitals"), Cycle ("Log symptoms"). The dock shows the
 * buttons; taps come here.
 */
public interface DockActions {

    /** The labelled capsule. */
    void onDockPrimary();

    /** The round button next to it, where the screen has one (Meds: scan a prescription). */
    default void onDockSecondary() {
    }
}
