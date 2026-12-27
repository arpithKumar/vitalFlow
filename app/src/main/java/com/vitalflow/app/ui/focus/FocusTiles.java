package com.vitalflow.app.ui.focus;

import android.content.Context;
import android.content.res.ColorStateList;

import androidx.core.content.ContextCompat;

import com.vitalflow.app.databinding.ItemFocusTileBinding;

/** Fills a focus tile (onboarding) from its look. */
public final class FocusTiles {

    private FocusTiles() {
    }

    public static void bind(ItemFocusTileBinding tile, FocusLook look) {
        Context c = tile.getRoot().getContext();
        tile.imgFocus.setImageResource(look.icon);
        tile.imgFocus.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(c, look.hue)));
        tile.imgFocus.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(c, look.wash)));
        tile.tvFocusName.setText(look.label);
        tile.tvFocusNote.setText(look.note);
    }
}
