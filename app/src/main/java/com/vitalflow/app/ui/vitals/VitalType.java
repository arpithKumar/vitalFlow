package com.vitalflow.app.ui.vitals;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.vitalflow.app.R;

/**
 * The four readings. {@link #stored} is the name saved with each reading and shared with Health
 * Connect, Home and the PDF report, so it never changes; {@link #label} is what people see.
 */
public enum VitalType {
    HEART_RATE("Heart Rate", "bpm", 60f, 100f, R.string.vitals_type_heart_rate, R.string.vitals_in_sentence_heart_rate, R.drawable.ic_tb_heartbeat,
            R.color.lumen_hue_rose, R.color.lumen_wash_rose),
    BLOOD_PRESSURE("Blood Pressure", "mmHg", 90f, 120f, R.string.vitals_type_blood_pressure, R.string.vitals_in_sentence_blood_pressure, R.drawable.ic_tb_activity,
            R.color.lumen_hue_violet, R.color.lumen_wash_violet),
    SPO2("Oxygen (SpO2)", "%", 95f, 100f, R.string.vitals_type_spo2, R.string.vitals_in_sentence_spo2, R.drawable.ic_tb_wind,
            R.color.lumen_hue_blue, R.color.lumen_wash_blue),
    WEIGHT("Weight", "kg", Float.NaN, Float.NaN, R.string.vitals_type_weight, R.string.vitals_in_sentence_weight, R.drawable.ic_tb_scale,
            R.color.lumen_hue_amber, R.color.lumen_wash_amber);

    public final String stored;
    public final String unit;
    /** The usual range drawn behind the chart (systolic for blood pressure); none for weight. */
    final float bandLow, bandHigh;
    public @StringRes final int label;
    /** The name inside a sentence (lower case where the language does that). */
    public @StringRes final int inSentence;
    public @DrawableRes final int icon;
    public @ColorRes final int hue, wash;

    VitalType(String stored, String unit, float bandLow, float bandHigh, @StringRes int label,
              @StringRes int inSentence, @DrawableRes int icon, @ColorRes int hue, @ColorRes int wash) {
        this.stored = stored;
        this.unit = unit;
        this.bandLow = bandLow;
        this.bandHigh = bandHigh;
        this.label = label;
        this.inSentence = inSentence;
        this.icon = icon;
        this.hue = hue;
        this.wash = wash;
    }

    boolean hasBand() {
        return !Float.isNaN(bandLow);
    }

    @Nullable
    public static VitalType of(@Nullable String stored) {
        for (VitalType t : values()) if (t.stored.equals(stored)) return t;
        return null;
    }
}
