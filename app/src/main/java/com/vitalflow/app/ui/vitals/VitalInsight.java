package com.vitalflow.app.ui.vitals;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.Vital;

/**
 * The note under the chart about the latest reading. It never treats or diagnoses: it says how
 * the reading compares with the usual range, suggests measuring again at rest, and when to talk
 * to a doctor or get help.
 */
record VitalInsight(Kind kind, Message message, int value) {

    enum Kind { TIP, ATTENTION }

    enum Message { HR_SLEEP_TIP, HR_HIGH, HR_HIGH_MISSED_MEDS, SPO2_LOW, SPO2_VERY_LOW }

    /** The tag saved by New reading when "Missed meds" is chosen. */
    static final String MISSED_MEDS_TAG = "Missed Meds";

    @Nullable
    static VitalInsight of(@Nullable Vital latest) {
        if (latest == null) return null;
        VitalType type = VitalType.of(latest.getType());
        int value;
        try {
            value = Integer.parseInt(latest.getValue1());
        } catch (NumberFormatException | NullPointerException e) {
            return null;
        }
        if (type == VitalType.HEART_RATE) {
            if (value > 100) {
                boolean missedMeds = latest.getContextTags() != null && latest.getContextTags().contains(MISSED_MEDS_TAG);
                return new VitalInsight(Kind.ATTENTION, missedMeds ? Message.HR_HIGH_MISSED_MEDS : Message.HR_HIGH, value);
            }
            return new VitalInsight(Kind.TIP, Message.HR_SLEEP_TIP, value);
        }
        if (type == VitalType.SPO2) {
            if (value < 90) return new VitalInsight(Kind.ATTENTION, Message.SPO2_VERY_LOW, value);
            if (value < 95) return new VitalInsight(Kind.ATTENTION, Message.SPO2_LOW, value);
        }
        return null;
    }
}
