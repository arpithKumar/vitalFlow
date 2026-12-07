package com.vitalflow.app.ui.home;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import com.vitalflow.app.R;

/** The health companion's mood from today's water and steps. */
enum HealthPet {
    THRIVING(R.drawable.ic_tb_mood_happy, R.string.home_pet_thriving),
    GROWING(R.drawable.ic_tb_mood_smile, R.string.home_pet_growing),
    WILTING(R.drawable.ic_tb_mood_sad, R.string.home_pet_wilting);

    @DrawableRes final int icon;
    @StringRes final int status;

    HealthPet(@DrawableRes int icon, @StringRes int status) {
        this.icon = icon;
        this.status = status;
    }

    static HealthPet of(int waterMl, int goalMl, int steps) {
        float water = goalMl > 0 ? (float) waterMl / goalMl : 0;
        if (water >= 1f || steps >= 8000) return THRIVING;
        if (water >= 0.4f || steps >= 3000) return GROWING;
        return WILTING;
    }
}
