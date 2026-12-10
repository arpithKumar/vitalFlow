package com.vitalflow.app.ui.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.core.content.ContextCompat;

import com.vitalflow.app.R;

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
        Context c = requireContext();
        int timeColor = R.color.lumen_ink;
        switch (r.kind()) {
            case NO_MEDS:
                binding.tvNextMedName.setText(R.string.home_no_meds);
                binding.tvNextMedTime.setText(R.string.home_no_meds_hint);
                break;
            case NONE_TODAY:
                binding.tvNextMedName.setText(R.string.home_none_today);
                binding.tvNextMedTime.setText("");
                break;
            case ALL_DONE:
                binding.tvNextMedName.setText(R.string.home_all_done);
                binding.tvNextMedTime.setText(R.string.home_all_done_hint);
                break;
            default:
                String time = r.time().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
                binding.tvNextMedName.setText(r.med().getName());
                // A dose whose time has passed is shown as overdue, not as "All Done".
                if (r.kind() == NextDose.Kind.OVERDUE) {
                    binding.tvNextMedTime.setText(c.getString(R.string.home_overdue, time));
                    timeColor = R.color.lumen_signal_text;
                } else {
                    binding.tvNextMedTime.setText(time);
                }
                break;
        }
        binding.tvNextMedTime.setTextColor(ContextCompat.getColor(c, timeColor));
    }

    private void showToday(List<Medication> meds) {
        if (binding == null) return;
        TodaysDoses doses = TodaysDoses.of(meds, LocalDate.now());
        float fraction = doses.expected() == 0 ? 0f : (float) doses.taken() / doses.expected();
        binding.ringMeds.setProgress(fraction);
        if (doses.expected() == 0) {
            binding.cardAdherence.setVisibility(View.GONE);
            return;
        }
        Context c = requireContext();
        int percent = doses.percent();
        binding.cardAdherence.setVisibility(View.VISIBLE);
        binding.tvAdherencePercent.setText(c.getString(R.string.home_percent, percent));
        ValueAnimator progress = ValueAnimator.ofFloat(binding.ringAdherence.getProgress(), fraction);
        progress.addUpdateListener(a -> {
            if (binding != null) binding.ringAdherence.setProgress((float) a.getAnimatedValue());
        });
        progress.setDuration(800);
        progress.setInterpolator(new DecelerateInterpolator());
        progress.start();

        String label;
        if (percent == 100) {
            label = c.getString(R.string.home_doses_perfect);
            celebrateOncePerDay();
        } else if (percent >= 75) {
            label = c.getString(R.string.home_doses_almost);
        } else if (percent >= 50) {
            int left = doses.expected() - doses.taken();
            label = c.getResources().getQuantityString(R.plurals.home_doses_remaining, left, left);
        } else {
            label = c.getString(R.string.home_doses_reminder);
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
