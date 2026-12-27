package com.vitalflow.app.data.account;

/**
 * How much you've logged in each focus area (yours only, never family members'). Ticks the
 * one-time "Choose your focus" sheet and says what is kept when an area is turned off.
 */
public class FocusCounts {
    public int meds;
    public int cycleDays;
    public int heartReadings;
    public int weightReadings;
    public int sleepNights;
    public int stepDays;
    public int workouts;

    public int of(String area) {
        return switch (area) {
            case FocusChoice.MEDICINES -> meds;
            case FocusChoice.CYCLE -> cycleDays;
            case FocusChoice.HEART -> heartReadings;
            case FocusChoice.WEIGHT -> weightReadings;
            case FocusChoice.SLEEP -> sleepNights;
            case FocusChoice.STEPS -> stepDays;
            case FocusChoice.FITNESS -> workouts;
            default -> 0;
        };
    }

    /** The areas with anything logged. */
    public FocusChoice logged() {
        return FocusChoice.fromLogs(meds > 0, cycleDays > 0, heartReadings > 0, weightReadings > 0,
                sleepNights > 0, stepDays > 0, workouts > 0);
    }
}
