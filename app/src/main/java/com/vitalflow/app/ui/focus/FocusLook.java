package com.vitalflow.app.ui.focus;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import com.vitalflow.app.R;
import com.vitalflow.app.data.account.FocusChoice;

/** How each focus area looks: name, short note, what it turns on, icon and colours. */
public enum FocusLook {
    MEDICINES(FocusChoice.MEDICINES, R.string.focus_medicines, R.string.focus_medicines_note,
            R.string.focus_medicines_does, R.drawable.ic_tb_pill, R.color.lumen_hue_violet, R.color.lumen_wash_violet),
    CYCLE(FocusChoice.CYCLE, R.string.focus_cycle, R.string.focus_cycle_note,
            R.string.focus_cycle_does, R.drawable.ic_tb_calendar, R.color.lumen_hue_magenta, R.color.lumen_wash_magenta),
    HEART(FocusChoice.HEART, R.string.focus_heart, R.string.focus_heart_note,
            R.string.focus_heart_does, R.drawable.ic_tb_heartbeat, R.color.lumen_hue_rose, R.color.lumen_wash_rose),
    WEIGHT(FocusChoice.WEIGHT, R.string.focus_weight, R.string.focus_weight_note,
            R.string.focus_weight_does, R.drawable.ic_tb_scale, R.color.lumen_hue_blue, R.color.lumen_wash_blue),
    SLEEP(FocusChoice.SLEEP, R.string.focus_sleep, R.string.focus_sleep_note,
            R.string.focus_sleep_does, R.drawable.ic_tb_moon, R.color.lumen_hue_amber, R.color.lumen_wash_amber),
    STEPS(FocusChoice.STEPS, R.string.focus_steps, R.string.focus_steps_note,
            R.string.focus_steps_does, R.drawable.ic_tb_walk, R.color.lumen_hue_green, R.color.lumen_wash_green),
    FITNESS(FocusChoice.FITNESS, R.string.focus_fitness, R.string.focus_fitness_note,
            R.string.focus_fitness_does, R.drawable.ic_tb_barbell, R.color.lumen_hue_green, R.color.lumen_wash_green);

    public final String area;
    @StringRes public final int label;
    @StringRes public final int note;
    @StringRes public final int does;
    @DrawableRes public final int icon;
    @ColorRes public final int hue;
    @ColorRes public final int wash;

    FocusLook(String area, int label, int note, int does, int icon, int hue, int wash) {
        this.area = area;
        this.label = label;
        this.note = note;
        this.does = does;
        this.icon = icon;
        this.hue = hue;
        this.wash = wash;
    }

    public static FocusLook of(String area) {
        for (FocusLook look : values()) if (look.area.equals(area)) return look;
        throw new IllegalArgumentException(area);
    }
}
