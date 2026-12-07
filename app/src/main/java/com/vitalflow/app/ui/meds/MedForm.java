package com.vitalflow.app.ui.meds;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.annotation.PluralsRes;
import androidx.annotation.StringRes;

import com.vitalflow.app.R;

import java.util.Locale;

/**
 * A medicine's form. {@link #stored} is saved with the medication (database, backups) and never
 * changes; the label, colour, icon and unit are what people see.
 */
enum MedForm {
    PILL("Pill", R.string.med_form_pill, R.drawable.ic_tb_pill, R.color.lumen_hue_violet, R.color.lumen_wash_violet, R.plurals.med_left_pills),
    CAPSULE("Capsule", R.string.med_form_capsule, R.drawable.ic_tb_capsule, R.color.lumen_hue_green, R.color.lumen_wash_green, R.plurals.med_left_capsules),
    LIQUID("Liquid", R.string.med_form_liquid, R.drawable.ic_tb_droplet, R.color.lumen_hue_amber, R.color.lumen_wash_amber, R.plurals.med_left_ml),
    INJECTION("Injection", R.string.med_form_injection, R.drawable.ic_tb_vaccine, R.color.lumen_hue_blue, R.color.lumen_wash_blue, R.plurals.med_left_units);

    /** Refill warning at this many left or fewer. */
    static final int LOW_STOCK = 5;

    final String stored;
    @StringRes final int label;
    @DrawableRes final int icon;
    @ColorRes final int hue, wash;
    /** "%d pills left" and the like. */
    @PluralsRes final int left;

    MedForm(String stored, @StringRes int label, @DrawableRes int icon, @ColorRes int hue, @ColorRes int wash,
            @PluralsRes int left) {
        this.stored = stored;
        this.label = label;
        this.icon = icon;
        this.hue = hue;
        this.wash = wash;
        this.left = left;
    }

    /** The saved form, in any case; anything else (or none) counts as a pill. */
    static MedForm of(@Nullable String stored) {
        if (stored != null) {
            String s = stored.trim().toLowerCase(Locale.ROOT);
            for (MedForm f : values()) if (f.stored.toLowerCase(Locale.ROOT).equals(s)) return f;
        }
        return PILL;
    }

    static boolean isLowStock(int left) {
        return left <= LOW_STOCK;
    }
}
