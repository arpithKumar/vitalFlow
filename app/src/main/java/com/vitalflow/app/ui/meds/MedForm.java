package com.vitalflow.app.ui.meds;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.annotation.PluralsRes;
import androidx.annotation.StringRes;

import com.vitalflow.app.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A medicine's form. {@link #stored} is saved with the medication (database, backups, Excel, the
 * prescription scan) and never changes; the label, colour, icon, dose hint and stock wording are
 * what people see. The first four ({@link #common}) show in the sheet; the rest behind "More".
 */
enum MedForm {
    PILL("Pill", true, R.string.med_form_pill, R.drawable.ic_tb_pill, R.color.lumen_hue_violet, R.color.lumen_wash_violet,
            R.string.add_med_dose_hint, R.string.add_med_qty_pills, R.string.add_med_qty_hint_pack, R.plurals.med_left_pills),
    CAPSULE("Capsule", true, R.string.med_form_capsule, R.drawable.ic_tb_capsule, R.color.lumen_hue_green, R.color.lumen_wash_green,
            R.string.add_med_dose_hint_capsule, R.string.add_med_qty_capsules, R.string.add_med_qty_hint_pack, R.plurals.med_left_capsules),
    LIQUID("Liquid", true, R.string.med_form_liquid, R.drawable.ic_tb_droplet, R.color.lumen_hue_amber, R.color.lumen_wash_amber,
            R.string.add_med_dose_hint_liquid, R.string.add_med_qty_liquid, R.string.add_med_qty_hint_liquid, R.plurals.med_left_ml),
    INJECTION("Injection", true, R.string.med_form_injection, R.drawable.ic_tb_vaccine, R.color.lumen_hue_blue, R.color.lumen_wash_blue,
            R.string.add_med_dose_hint_injection, R.string.add_med_qty_injection, R.string.add_med_qty_hint_injection, R.plurals.med_left_units),
    INHALER("Inhaler", false, R.string.med_form_inhaler, R.drawable.ic_tb_lungs, R.color.lumen_hue_blue, R.color.lumen_wash_blue,
            R.string.add_med_dose_hint_inhaler, R.string.add_med_qty_inhaler, R.string.add_med_qty_hint_inhaler, R.plurals.med_left_puffs),
    DROPS("Drops", false, R.string.med_form_drops, R.drawable.ic_tb_droplets, R.color.lumen_hue_blue, R.color.lumen_wash_blue,
            R.string.add_med_dose_hint_drops, R.string.add_med_qty_drops, R.string.add_med_qty_hint_drops, R.plurals.med_left_doses),
    SPRAY("Spray", false, R.string.med_form_spray, R.drawable.ic_tb_spray, R.color.lumen_hue_magenta, R.color.lumen_wash_magenta,
            R.string.add_med_dose_hint_spray, R.string.add_med_qty_spray, R.string.add_med_qty_hint_spray, R.plurals.med_left_sprays),
    CREAM("Cream", false, R.string.med_form_cream, R.drawable.ic_tb_bottle, R.color.lumen_hue_amber, R.color.lumen_wash_amber,
            R.string.add_med_dose_hint_cream, 0, 0, 0),
    PATCH("Patch", false, R.string.med_form_patch, R.drawable.ic_tb_bandage, R.color.lumen_hue_rose, R.color.lumen_wash_rose,
            R.string.add_med_dose_hint_patch, R.string.add_med_qty_patch, R.string.add_med_qty_hint_patch, R.plurals.med_left_patches),
    SACHET("Sachet", false, R.string.med_form_sachet, R.drawable.ic_tb_package, R.color.lumen_hue_green, R.color.lumen_wash_green,
            R.string.add_med_dose_hint_sachet, R.string.add_med_qty_sachet, R.string.add_med_qty_hint_patch, R.plurals.med_left_sachets),
    OTHER("Other", false, R.string.med_form_other, R.drawable.ic_tb_dots, R.color.lumen_muted, R.color.lumen_paper_alt,
            R.string.add_med_dose_hint_other, R.string.add_med_qty_other, R.string.add_med_qty_hint_pack, R.plurals.med_left_doses);

    /** Refill warning at this many left or fewer. */
    static final int LOW_STOCK = 5;

    final String stored;
    /** Shown in the sheet without tapping "More". */
    final boolean common;
    @StringRes final int label;
    @DrawableRes final int icon;
    @ColorRes final int hue, wash;
    @StringRes final int doseHint;
    /** The stock field's label and example; 0 when the form's stock isn't counted (a cream). */
    @StringRes final int quantityLabel, quantityHint;
    /** "%d pills left" and the like; 0 when not counted. */
    @PluralsRes final int left;

    MedForm(String stored, boolean common, @StringRes int label, @DrawableRes int icon, @ColorRes int hue,
            @ColorRes int wash, @StringRes int doseHint, @StringRes int quantityLabel, @StringRes int quantityHint,
            @PluralsRes int left) {
        this.stored = stored;
        this.common = common;
        this.label = label;
        this.icon = icon;
        this.hue = hue;
        this.wash = wash;
        this.doseHint = doseHint;
        this.quantityLabel = quantityLabel;
        this.quantityHint = quantityHint;
        this.left = left;
    }

    /** False for forms without a count (a tube of cream): no stock field, line or refill alert. */
    boolean counted() {
        return left != 0;
    }

    /** The saved form, in any case; anything else (or none) counts as a pill. */
    static MedForm of(@Nullable String stored) {
        if (stored != null) {
            String s = stored.trim().toLowerCase(Locale.ROOT);
            for (MedForm f : values()) if (f.stored.toLowerCase(Locale.ROOT).equals(s)) return f;
        }
        return PILL;
    }

    /** The saved names, for the AI reading a prescription ("Pill, Capsule, …"). */
    static String storedNames() {
        List<String> names = new ArrayList<>();
        for (MedForm f : values()) names.add(f.stored);
        return String.join(", ", names);
    }

    static boolean isLowStock(int left) {
        return left <= LOW_STOCK;
    }
}
