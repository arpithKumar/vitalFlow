package com.vitalflow.app.ui.lumen;

import android.content.Context;
import android.content.res.ColorStateList;

import androidx.annotation.ColorRes;
import androidx.core.content.ContextCompat;

import com.google.android.material.chip.Chip;
import com.vitalflow.app.R;

/** Lumen choice chips: outlined when off, filled with a wash (and no outline) when chosen. */
public final class ChoiceChips {

    private static final int[][] STATES = {{android.R.attr.state_checked}, {}};

    private ChoiceChips() {
    }

    public static void tint(Chip chip, @ColorRes int wash) {
        Context c = chip.getContext();
        chip.setChipBackgroundColor(new ColorStateList(STATES,
                new int[]{ContextCompat.getColor(c, wash), android.graphics.Color.TRANSPARENT}));
        chip.setChipStrokeColor(new ColorStateList(STATES,
                new int[]{android.graphics.Color.TRANSPARENT, ContextCompat.getColor(c, R.color.lumen_outline)}));
    }
}
