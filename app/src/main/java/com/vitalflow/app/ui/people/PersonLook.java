package com.vitalflow.app.ui.people;

import androidx.annotation.ColorRes;
import androidx.annotation.StringRes;

import com.vitalflow.app.R;
import com.vitalflow.app.data.people.Person;

import java.util.List;

/** How a person looks on screen: their colour, initial and labels. Stored names stay English. */
public final class PersonLook {

    private PersonLook() {
    }

    /** Labels for {@link Person#RELATIONS}, same order. */
    public static final List<Integer> RELATION_LABELS = List.of(R.string.relation_parent, R.string.relation_child,
            R.string.relation_partner, R.string.relation_other);
    /** Labels for {@link Person#HUES}, same order. */
    public static final List<Integer> HUE_LABELS = List.of(R.string.person_colour_rose, R.string.person_colour_violet,
            R.string.person_colour_blue, R.string.person_colour_green, R.string.person_colour_amber);
    /** Labels for {@link Person#AREAS}, same order. */
    public static final List<Integer> AREA_LABELS = List.of(R.string.area_medicines, R.string.area_water,
            R.string.area_readings, R.string.area_cycle, R.string.area_fitness);

    private static final List<Integer> HUE = List.of(R.color.lumen_hue_rose, R.color.lumen_hue_violet,
            R.color.lumen_hue_blue, R.color.lumen_hue_green, R.color.lumen_hue_amber);
    private static final List<Integer> WASH = List.of(R.color.lumen_wash_rose, R.color.lumen_wash_violet,
            R.color.lumen_wash_blue, R.color.lumen_wash_green, R.color.lumen_wash_amber);

    @ColorRes
    public static int hue(String hue) {
        if (YOU.equals(hue)) return com.vitalflow.app.R.color.lumen_ink;
        return HUE.get(index(hue));
    }

    @ColorRes
    public static int wash(String hue) {
        if (YOU.equals(hue)) return com.vitalflow.app.R.color.lumen_paper_alt;
        return WASH.get(index(hue));
    }

    /** Your own colour in pick lists: neutral ink, so no family colour is taken. */
    public static final String YOU = "you";

    private static int index(String hue) {
        int i = Person.HUES.indexOf(hue);
        return Math.max(i, 0);
    }

    @StringRes
    public static int relationLabel(String relation) {
        int i = Person.RELATIONS.indexOf(relation);
        return RELATION_LABELS.get(i < 0 ? RELATION_LABELS.size() - 1 : i);
    }

    /** The first letter of the name, for the round badge. */
    public static String initial(String name) {
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return "?";
        return trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).toUpperCase(java.util.Locale.getDefault());
    }
}
