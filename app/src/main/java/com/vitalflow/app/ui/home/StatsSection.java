package com.vitalflow.app.ui.home;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;

import androidx.core.content.ContextCompat;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.databinding.FragmentHomeBinding;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.HealthConnectManager;
import com.vitalflow.app.utils.HealthConnectVitals;
import com.vitalflow.app.utils.HealthDataPermissions;
import com.vitalflow.app.workers.HealthSyncWorker;

import java.text.MessageFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** Steps, sleep, heart rate, mood and the health companion; steps come from the sensor and Health Connect. */
final class StatsSection extends HomeSection {

    /** Phone setting: the Health Connect permissions the user has been asked about. */
    private static final String KEY_HC_ASKED_FOR = "hc_perms_asked_for";
    private static final int[] MOOD_COLORS = {0xFFEF9A9A, 0xFFFFCC80, 0xFFFFF59D, 0xFFA5D6A7, 0xFF66BB6A};

    private final HealthConnectManager healthConnect;
    private ValueAnimator stepsAnimator;

    StatsSection(HomeFragment host, FragmentHomeBinding binding, HealthConnectManager healthConnect) {
        super(host, binding);
        this.healthConnect = healthConnect;

        ImageView[] moods = moods();
        for (int i = 0; i < moods.length; i++) {
            int rating = i + 1;
            moods[i].setOnClickListener(v -> {
                DailyHealth day = host.today();
                if (day != null) {
                    day.setMoodRating(rating);
                    host.saveDay();
                }
            });
        }

        viewModel.getLatestHeartRate().observe(getViewLifecycleOwner(), vital -> {
            if (this.binding == null) return;
            this.binding.tvHeartRateValue.setText(vital != null
                    ? MessageFormat.format("{0} {1}", vital.getValue1(), vital.getUnit()) : "-- bpm");
        });

        ObjectAnimator pulse = ObjectAnimator.ofPropertyValuesHolder(binding.imgHeartPulse,
                PropertyValuesHolder.ofFloat("scaleX", 1.15f), PropertyValuesHolder.ofFloat("scaleY", 1.15f));
        pulse.setDuration(600);
        pulse.setRepeatCount(ObjectAnimator.INFINITE);
        pulse.setRepeatMode(ObjectAnimator.REVERSE);
        pulse.start();
    }

    @Override
    void release() {
        if (stepsAnimator != null) stepsAnimator.cancel();
        stepsAnimator = null;
        super.release();
    }

    void show(DailyHealth day) {
        if (binding == null) return;
        animateSteps(day.getStepCount());
        binding.tvSleepValue.setText(day.getSleepDuration());
        loadYesterdayTrend(day);
        showMood(day);
        showPet(day);
    }

    /** A step count from the sensor or Health Connect; kept when higher (or within a few steps). */
    void steps(int count) {
        DailyHealth day = host.today();
        if (day == null) return;
        if (count > day.getStepCount()) {
            day.setStepCount(count);
            show(day);
            host.saveDay();
        } else if (Math.abs(count - day.getStepCount()) < 5) {
            day.setStepCount(count);
            show(day);
        }
    }

    private ImageView[] moods() {
        return new ImageView[]{binding.mood1, binding.mood2, binding.mood3, binding.mood4, binding.mood5};
    }

    private void showMood(DailyHealth day) {
        ImageView[] moods = moods();
        int selected = day.getMoodRating() - 1;
        for (int i = 0; i < moods.length; i++) {
            ImageView m = moods[i];
            if (i == selected) {
                m.setColorFilter(MOOD_COLORS[i]);
                m.animate().scaleX(1.3f).scaleY(1.3f).setDuration(200).start();
            } else {
                m.setColorFilter(ContextCompat.getColor(requireContext(), R.color.text_day_other_month));
                m.animate().scaleX(1f).scaleY(1f).setDuration(200).start();
            }
        }
    }

    private void showPet(DailyHealth day) {
        HealthPet pet = HealthPet.of(day.getWaterIntakeMl(), day.getWaterGoalMl(), day.getStepCount());
        binding.tvPetEmoji.setText(pet.emoji);
        binding.tvPetStatus.setText(pet.status);
        if (pet == HealthPet.THRIVING) {
            binding.tvPetEmoji.animate().translationY(-15f).setDuration(400)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> {
                        if (binding != null) binding.tvPetEmoji.animate().translationY(0f).setDuration(400).start();
                    }).start();
        } else {
            binding.tvPetEmoji.setTranslationY(0f);
        }
    }

    private void animateSteps(int target) {
        if (stepsAnimator != null) stepsAnimator.cancel();
        stepsAnimator = ValueAnimator.ofInt(0, target);
        stepsAnimator.setDuration(1200);
        stepsAnimator.setInterpolator(new DecelerateInterpolator());
        stepsAnimator.addUpdateListener(a -> {
            if (binding == null) return;
            binding.tvStepsValue.setText(String.format(Locale.US, "%,d", (int) a.getAnimatedValue()));
        });
        stepsAnimator.start();
    }

    private void loadYesterdayTrend(DailyHealth today) {
        disposables.add(viewModel.getDayOnce(DateKeys.day(LocalDate.now().minusDays(1)))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(yesterday -> {
                    if (binding == null) return;
                    int diff = today.getStepCount() - yesterday.getStepCount();
                    if (yesterday.getStepCount() > 0) {
                        binding.tvStepsTrend.setVisibility(View.VISIBLE);
                        boolean up = diff >= 0;
                        binding.tvStepsTrend.setText((up ? "▲ " : "▼ ") + String.format(Locale.US, "%,d", Math.abs(diff)) + " vs yesterday");
                        binding.tvStepsTrend.setTextColor(ContextCompat.getColor(requireContext(),
                                up ? R.color.trend_up : R.color.trend_down));
                    }
                    binding.tvSleepTrend.setVisibility(View.GONE);
                }, e -> { /* no data for yesterday: no trend */ }));
    }

    // --- Health Connect ---

    /** Shows what is allowed, and asks once for each permission (again only when an update adds one). */
    void checkHealthConnect() {
        if (!healthConnect.isAvailable()) return;
        healthConnect.checkPermissions(granted -> {
            if (!isAdded()) return null;
            if (!granted.isEmpty()) fetchHealthConnect();
            SharedPreferences prefs = requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
            Set<String> askedBefore = prefs.getStringSet(KEY_HC_ASKED_FOR, null);
            if (askedBefore == null) {
                askedBefore = prefs.getBoolean("hc_perms_asked", false)
                        ? HealthDataPermissions.ASKED_BEFORE_VITALS : Collections.emptySet();
            }
            Set<String> wanted = healthConnect.getPermissionsToRequest();
            if (healthConnect.hasHealthConnect()
                    && !HealthDataPermissions.notYetAsked(wanted, granted, askedBefore).isEmpty()) {
                Set<String> asked = new HashSet<>(askedBefore);
                asked.addAll(wanted);
                prefs.edit().putStringSet(KEY_HC_ASKED_FOR, asked).apply();
                host.requestHealthConnect(wanted);
            }
            return null;
        });
    }

    void fetchHealthConnect() {
        if (!healthConnect.isAvailable()) return;
        healthConnect.readTodaySteps(steps -> {
            if (isAdded() && getActivity() != null) getActivity().runOnUiThread(() -> steps(steps.intValue()));
            return null;
        });
        // Today's average heart rate: one Vitals entry per day, updated as the day goes on.
        healthConnect.readAvgHeartRate(avgBpm -> {
            if (avgBpm > 0 && isAdded()) {
                viewModel.insertVital(new HealthConnectVitals(ZoneId.systemDefault())
                        .dailyHeartRate(LocalDate.now(), avgBpm, Instant.now()));
            }
            return null;
        });
        healthConnect.readSleepAndCalories((calories, sleep) -> {
            if (getActivity() != null) getActivity().runOnUiThread(() -> {
                DailyHealth day = host.today();
                if (day == null) return;
                if (!sleep.equals("0h 0m")) day.setSleepDuration(sleep);
                host.saveDay();
                show(day);
            });
            return null;
        });
        HealthSyncWorker.schedule(requireContext());
    }
}
