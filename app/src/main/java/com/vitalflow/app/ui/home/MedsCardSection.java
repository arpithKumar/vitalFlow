package com.vitalflow.app.ui.home;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.databinding.FragmentHomeBinding;
import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;

/** Medicines on Home: the "Up next" card and today's doses. */
final class MedsCardSection extends HomeSection {

    private static final String KEY_CELEBRATED = "doses_celebrated_date";

    MedsCardSection(HomeFragment host, FragmentHomeBinding binding) {
        super(host, binding);
    }

    void show(List<Medication> meds) {
        showNext(meds);
        showToday(meds);
    }

    private void showNext(List<Medication> meds) {
        if (binding == null) return;
        NextDose.Result r = NextDose.of(meds, LocalDateTime.now());
        switch (r.kind()) {
            case NO_MEDS:
                binding.tvNextMedName.setText("No Meds");
                binding.tvNextMedTime.setText("Add Prescription");
                break;
            case NONE_TODAY:
                binding.tvNextMedName.setText("No Active");
                binding.tvNextMedTime.setText("Prescriptions");
                break;
            case ALL_DONE:
                binding.tvNextMedName.setText("All Done");
                binding.tvNextMedTime.setText("See you tomorrow");
                break;
            default:
                String time = r.time().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
                binding.tvNextMedName.setText(r.med().getName());
                // A dose whose time has passed is shown as overdue, not as "All Done".
                binding.tvNextMedTime.setText(r.kind() == NextDose.Kind.OVERDUE ? "Overdue · " + time : time);
                break;
        }
    }

    private void showToday(List<Medication> meds) {
        if (binding == null) return;
        TodaysDoses doses = TodaysDoses.of(meds, LocalDate.now());
        if (doses.expected() == 0) {
            binding.cardAdherence.setVisibility(View.GONE);
            return;
        }
        int percent = doses.percent();
        binding.cardAdherence.setVisibility(View.VISIBLE);
        binding.tvAdherencePercent.setText(percent + "%");
        ObjectAnimator progress = ObjectAnimator.ofInt(binding.progressAdherence, "progress", 0, percent);
        progress.setDuration(800);
        progress.setInterpolator(new DecelerateInterpolator());
        progress.start();

        String label;
        if (percent == 100) {
            label = "Perfect today! 🎉";
            celebrateOncePerDay();
        } else if (percent >= 75) {
            label = "Great job, almost there!";
        } else if (percent >= 50) {
            label = doses.expected() - doses.taken() + " dose(s) remaining today";
        } else {
            label = "Don't forget your medications";
        }
        binding.tvAdherenceLabel.setText(label);
    }

    /** Confetti the first time all of today's doses are taken, not on every refresh. */
    private void celebrateOncePerDay() {
        SharedPreferences prefs = requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        String today = DateKeys.today();
        if (today.equals(prefs.getString(KEY_CELEBRATED, null))) return;
        prefs.edit().putString(KEY_CELEBRATED, today).apply();
        host.celebrate();
    }
}
