package com.vitalflow.app.ui.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.widget.TextViewCompat;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.databinding.FragmentHomeBinding;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.Goals;
import com.vitalflow.app.utils.HealthConnectManager;
import com.vitalflow.app.utils.HealthConnectVitals;
import com.vitalflow.app.utils.HealthDataPermissions;
import com.vitalflow.app.workers.HealthSyncWorker;

import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** Steps, sleep, heart rate, mood and the health companion; steps come from the sensor and Health Connect. */
final class StatsSection extends HomeSection {

    /** Phone setting: the Health Connect permissions the user has been asked about. */
    private static final String KEY_HC_ASKED_FOR = "hc_perms_asked_for";
    private static final NumberFormat NUMBER = NumberFormat.getIntegerInstance();

    private final HealthConnectManager healthConnect;
    private ValueAnimator stepsAnimator;
    /** The steps on screen, so a new count animates on from there rather than from zero. */
    private int shownSteps;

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
                    show(day);
                    host.write(viewModel.setMood(day.getDate(), rating, day.getWaterGoalMl()));
                }
            });
        }

        // Each row opens its history page, where its goal is set too.
        binding.cardSleep.setOnClickListener(v -> host.openPage(R.id.sleepFragment));
        binding.cardSteps.setOnClickListener(v -> host.openPage(R.id.stepsFragment));
        ViewCompat.replaceAccessibilityAction(binding.cardSleep, AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                requireContext().getString(R.string.home_open_sleep), null);
        ViewCompat.replaceAccessibilityAction(binding.cardSteps, AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                requireContext().getString(R.string.home_open_steps), null);

        viewModel.getLatestHeartRate().observe(getViewLifecycleOwner(), vital -> {
            if (this.binding == null) return;
            this.binding.tvHeartRateValue.setText(vital != null
                    ? requireContext().getString(R.string.home_hr_value, vital.getValue1(), vital.getUnit())
                    : requireContext().getString(R.string.home_hr_none));
        });
    }

    @Override
    void release() {
        if (stepsAnimator != null) stepsAnimator.cancel();
        stepsAnimator = null;
        super.release();
    }

    void show(DailyHealth day) {
        if (binding == null) return;
        Context c = requireContext();
        int stepGoal = stepGoal();
        float sleepGoal = sleepGoal();
        animateSteps(day.getStepCount());
        binding.ringSteps.setProgress(Trend.fraction(day.getStepCount(), stepGoal));
        binding.tvStepsLabel.setText(c.getString(R.string.home_steps_with_goal, NUMBER.format(stepGoal)));
        binding.tvSleepValue.setText(day.getSleepDuration());
        binding.ringSleep.setProgress(Trend.fraction(Trend.sleepMinutes(day.getSleepDuration()), sleepGoal * 60));
        binding.tvSleepLabel.setText(c.getString(R.string.home_sleep_with_goal, GoalHours.format(sleepGoal)));
        loadYesterdayTrend(day);
        showMood(day);
        showPet(day);
    }

    private int stepGoal() {
        return Goals.steps(requireContext());
    }

    private float sleepGoal() {
        return Goals.sleepHours(requireContext());
    }

    /**
     * A step count from the sensor or Health Connect. Always yours (kept when higher); shown only
     * while your own Home is shown.
     */
    void steps(int count) {
        if (count <= 0) return;
        host.write(viewModel.yourSteps(requireContext(), host.todayKey(), count));
        DailyHealth day = host.today();
        if (day == null || !day.getPersonId().isEmpty()) return;
        if (count > day.getStepCount() || Math.abs(count - day.getStepCount()) < 5) {
            day.setStepCount(count);
            show(day);
        }
    }

    private ImageView[] moods() {
        return new ImageView[]{binding.mood1, binding.mood2, binding.mood3, binding.mood4, binding.mood5};
    }

    /** The chosen face sits on an amber disc; the others stay quiet. */
    private void showMood(DailyHealth day) {
        ImageView[] moods = moods();
        int selected = day.getMoodRating() - 1;
        int chosen = ContextCompat.getColor(requireContext(), R.color.lumen_hue_amber);
        int quiet = ContextCompat.getColor(requireContext(), R.color.lumen_muted);
        for (int i = 0; i < moods.length; i++) {
            boolean on = i == selected;
            moods[i].setBackgroundResource(on ? R.drawable.bg_mood_circle_selected : R.drawable.bg_mood_circle);
            moods[i].setImageTintList(ColorStateList.valueOf(on ? chosen : quiet));
            moods[i].setSelected(on);
        }
    }

    private void showPet(DailyHealth day) {
        // With Steps off (Settings › Focus areas) the companion goes by water alone.
        boolean steps = com.vitalflow.app.data.account.FocusAreas.read(requireContext())
                .has(com.vitalflow.app.data.account.FocusChoice.STEPS);
        HealthPet pet = HealthPet.of(day.getWaterIntakeMl(), day.getWaterGoalMl(), steps ? day.getStepCount() : 0);
        binding.imgPetIcon.setImageResource(pet.icon);
        binding.tvPetStatus.setText(pet == HealthPet.WILTING && !steps ? R.string.home_pet_wilting_water : pet.status);
        if (pet == HealthPet.THRIVING) {
            binding.imgPetIcon.animate().translationY(-10f).setDuration(400)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> {
                        if (binding != null) binding.imgPetIcon.animate().translationY(0f).setDuration(400).start();
                    }).start();
        } else {
            binding.imgPetIcon.setTranslationY(0f);
        }
    }

    private void animateSteps(int target) {
        if (stepsAnimator != null) stepsAnimator.cancel();
        if (target == shownSteps) {
            binding.tvStepsValue.setText(NUMBER.format(target));
            return;
        }
        stepsAnimator = ValueAnimator.ofInt(shownSteps, target);
        shownSteps = target;
        stepsAnimator.setDuration(1200);
        stepsAnimator.setInterpolator(new DecelerateInterpolator());
        stepsAnimator.addUpdateListener(a -> {
            if (binding == null) return;
            binding.tvStepsValue.setText(NUMBER.format((int) a.getAnimatedValue()));
        });
        stepsAnimator.start();
    }

    private void loadYesterdayTrend(DailyHealth today) {
        disposables.add(viewModel.getDayOnce(DateKeys.day(LocalDate.now().minusDays(1)))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(yesterday -> {
                    if (binding == null) return;
                    showTrend(binding.tvStepsTrend, Trend.steps(today.getStepCount(), yesterday.getStepCount()));
                    showTrend(binding.tvSleepTrend, Trend.sleep(today.getSleepDuration(), yesterday.getSleepDuration()));
                }, e -> { /* no data for yesterday: no trend */ }));
    }

    /** A green capsule for up, a rose one for down; hidden when there is nothing to compare. */
    private void showTrend(TextView view, @Nullable Trend trend) {
        if (trend == null) {
            view.setVisibility(View.GONE);
            return;
        }
        Context c = requireContext();
        int ink = ContextCompat.getColor(c, trend.up ? R.color.lumen_hue_green : R.color.lumen_hue_rose);
        view.setVisibility(View.VISIBLE);
        view.setText(trend.label);
        view.setTextColor(ink);
        view.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(c,
                trend.up ? R.color.lumen_wash_green : R.color.lumen_wash_rose)));
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(
                trend.up ? R.drawable.ic_tb_trending_up : R.drawable.ic_tb_trending_down, 0, 0, 0);
        TextViewCompat.setCompoundDrawableTintList(view, ColorStateList.valueOf(ink));
        view.setContentDescription(c.getString(trend.up ? R.string.home_trend_more : R.string.home_trend_less, trend.label));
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
        healthConnect.readSleep(sleep -> {
            if (getActivity() != null) getActivity().runOnUiThread(() -> {
                if (sleep.equals("0h 0m") || binding == null) return;
                // Always yours; a night you logged yourself stays as you logged it (checked in the write).
                host.write(viewModel.yourSleep(requireContext(), host.todayKey(), sleep));
            });
            return null;
        });
        HealthSyncWorker.schedule(requireContext());
    }
}
