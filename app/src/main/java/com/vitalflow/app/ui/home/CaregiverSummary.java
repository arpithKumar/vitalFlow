package com.vitalflow.app.ui.home;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.utils.LoggedAverage;

import java.util.List;
import java.util.OptionalDouble;

/** The text shared from Home > Share with caregiver. Averages count only days with a log. */
final class CaregiverSummary {

    private CaregiverSummary() {
    }

    static String text(List<DailyHealth> lastWeek, List<Medication> meds, @Nullable String recentSleep, String date) {
        StringBuilder report = new StringBuilder();
        report.append("🩺 VitalFlow Health Summary\n");
        report.append("Generated on: ").append(date).append("\n\n");

        report.append("💊 ACTIVE MEDICATIONS:\n");
        if (meds == null || meds.isEmpty()) {
            report.append("- None logged.\n");
        } else {
            for (Medication m : meds) {
                report.append("- ").append(m.getName())
                        .append(" (").append(m.getDosage()).append(") ")
                        .append(" | ").append(m.getFrequencyPerDay()).append("x Daily\n");
            }
        }
        report.append("\n");

        report.append("📊 7-DAY TRENDS:\n");
        OptionalDouble water = OptionalDouble.empty(), steps = OptionalDouble.empty();
        if (lastWeek != null && !lastWeek.isEmpty()) {
            water = LoggedAverage.of(lastWeek.stream().mapToDouble(DailyHealth::getWaterIntakeMl).toArray());
            steps = LoggedAverage.of(lastWeek.stream().mapToDouble(DailyHealth::getStepCount).toArray());
        }
        if (!water.isPresent() && !steps.isPresent()) {
            report.append("- Not enough data logged yet.\n");
        } else {
            if (water.isPresent()) {
                report.append("- Avg Hydration: ").append(Math.round(water.getAsDouble())).append(" ml/day\n");
            }
            if (steps.isPresent()) {
                report.append("- Avg Steps: ").append(Math.round(steps.getAsDouble())).append(" steps/day\n");
            }
            if (recentSleep != null) report.append("- Recent Sleep: ").append(recentSleep).append("\n");
        }

        report.append("\nShared securely via the VitalFlow App.");
        return report.toString();
    }
}
