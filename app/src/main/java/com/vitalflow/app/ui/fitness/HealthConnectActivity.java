package com.vitalflow.app.ui.fitness;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;

import com.vitalflow.app.R;

/** The icon for an activity read from Health Connect ("Running", "Biking", …; stored in English). */
final class HealthConnectActivity {

    private HealthConnectActivity() {
    }

    @DrawableRes
    static int icon(@Nullable String activity) {
        if (activity == null) return R.drawable.ic_tb_activity;
        return switch (activity) {
            case "Running", "Running on a treadmill" -> R.drawable.ic_tb_run;
            case "Walking", "Hiking" -> R.drawable.ic_tb_walk;
            case "Biking", "Stationary biking" -> R.drawable.ic_tb_bike;
            case "Yoga", "Pilates", "Stretching" -> R.drawable.ic_tb_yoga;
            case "Weightlifting", "Strength training" -> R.drawable.ic_tb_barbell;
            case "Swimming" -> R.drawable.ic_tb_droplets;
            default -> R.drawable.ic_tb_activity;
        };
    }
}
