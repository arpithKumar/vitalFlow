package com.vitalflow.app.ui.focus;

import android.content.Context;
import android.content.res.ColorStateList;

import androidx.core.content.ContextCompat;

import com.vitalflow.app.databinding.ItemFocusSwitchRowBinding;
import com.vitalflow.app.ui.profile.SwitchRow;

/** Fills a focus area switch row (Settings page, one-time sheet). */
final class FocusRows {

    private FocusRows() {
    }

    static void bind(ItemFocusSwitchRowBinding row, FocusLook look, CharSequence summary) {
        Context c = row.getRoot().getContext();
        row.imgFocus.setImageResource(look.icon);
        row.imgFocus.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(c, look.hue)));
        row.imgFocus.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(c, look.wash)));
        row.tvFocusName.setText(look.label);
        row.tvFocusNote.setText(summary);
        SwitchRow.bind(row.getRoot(), row.switchFocus);
    }
}
