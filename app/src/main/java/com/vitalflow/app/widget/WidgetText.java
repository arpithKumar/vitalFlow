package com.vitalflow.app.widget;

import android.content.Context;

import androidx.annotation.Nullable;

import com.vitalflow.app.R;

import java.text.NumberFormat;

/** How widgets write their figures. */
final class WidgetText {

    private WidgetText() {
    }

    /** Millilitres as litres with one decimal, in the phone's number format ("1.3 L"). */
    static String litres(Context c, int ml) {
        NumberFormat f = NumberFormat.getNumberInstance();
        f.setMinimumFractionDigits(1);
        f.setMaximumFractionDigits(1);
        return c.getString(R.string.widget_litres, f.format(ml / 1000.0));
    }

    /** The day's sleep as saved ("7h 10m"), or a dash when none was recorded. */
    static String sleep(Context c, @Nullable String saved) {
        if (saved == null) return c.getString(R.string.widget_none);
        String s = saved.trim();
        boolean none = s.isEmpty() || s.equals("0h") || s.equals("0h 0m");
        return none ? c.getString(R.string.widget_none) : s;
    }
}
