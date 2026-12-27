package com.vitalflow.app.ui.home;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.animation.CycleInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.TranslateAnimation;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.utils.Goals;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.databinding.FragmentHomeBinding;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.reminders.ReminderAlarms;
import com.vitalflow.app.ui.meds.ExactAlarmSheet;

import java.text.NumberFormat;
import java.time.LocalDate;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Water: the orb and amount, quick-add chips, goal, reset, reminders and the 7-day bars.
 */
final class HydrationSection extends HomeSection {

    private static final NumberFormat NUMBER = NumberFormat.getIntegerInstance();

    /**
     * The amount currently on screen, for smooth counting to a new value.
     */
    private int displayedWaterAmount = 0;
    private boolean goalReachedTriggered = false;

    HydrationSection(HomeFragment host, FragmentHomeBinding binding) {
        super(host, binding);
        binding.chip250.setOnClickListener(v -> springChip(v, () -> addWater(250)));
        binding.chip500.setOnClickListener(v -> springChip(v, () -> addWater(500)));
        binding.chip750.setOnClickListener(v -> springChip(v, () -> addWater(750)));
        binding.chipCustom.setOnClickListener(v -> springChip(v, this::showCustomWaterDialog));
        binding.chipGoal.setOnClickListener(v -> showSetGoalDialog());
        binding.btnResetHydration.setOnClickListener(v -> resetHydration());
        binding.btnWaterReminder.setOnClickListener(v -> showReminderChoices());
        setUpWeekView();
    }

    /**
     * Shows today's water; animates when the amount changed from what is on screen.
     */
    void show(DailyHealth day) {
        if (binding == null) return;
        boolean animate = displayedWaterAmount != day.getWaterIntakeMl();
        int current = day.getWaterIntakeMl();
        int goal = day.getWaterGoalMl();

        if (animate) {
            animateTextCounter(displayedWaterAmount, current);
        } else {
            binding.tvIntakeAmount.setText(NUMBER.format(current));
            displayedWaterAmount = current;
        }
        binding.waterOrb.setLevel(goal > 0 ? (float) current / goal : 0f, animate);

        Context c = requireContext();
        if (current >= goal) {
            int extra = current - goal;
            binding.chipGoal.setText(extra > 0
                    ? c.getString(R.string.home_goal_reached_extra, NUMBER.format(extra))
                    : c.getString(R.string.home_goal_reached));
            binding.chipGoal.setChipIconResource(R.drawable.ic_tb_check);
            binding.chipGoal.setChipIconTint(ColorStateList.valueOf(ContextCompat.getColor(c, R.color.lumen_hue_green)));
            binding.chipGoal.setClickable(false);
            if (!goalReachedTriggered && animate) {
                host.celebrate();
                host.header().earnStreak();
                goalReachedTriggered = true;
            }
        } else {
            binding.chipGoal.setText(c.getString(R.string.home_goal, NUMBER.format(goal)));
            binding.chipGoal.setChipIconResource(R.drawable.ic_tb_pencil);
            binding.chipGoal.setChipIconTint(ColorStateList.valueOf(ContextCompat.getColor(c, R.color.lumen_ink)));
            binding.chipGoal.setClickable(true);
        }
        loadWeek();
    }

    /**
     * Adds water to today (chips, custom amount, voice log).
     */
    void addWater(int amount) {
        DailyHealth day = host.today();
        if (day == null || binding == null) return;
        int newTotal = day.getWaterIntakeMl() + amount;
        if (newTotal > day.getWaterGoalMl() + 2000) {
            triggerShakeError();
            Toast.makeText(getContext(), R.string.home_water_too_much, Toast.LENGTH_SHORT).show();
            return;
        }
        day.setWaterIntakeMl(newTotal);
        show(day);
        host.write(host.viewModel().addWater(day.getDate(), amount, day.getWaterGoalMl()));
        binding.getRoot().performHapticFeedback(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private void animateTextCounter(int start, int end) {
        ValueAnimator animator = ValueAnimator.ofInt(start, end);
        animator.setDuration(1000);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(animation -> {
            if (binding != null)
                binding.tvIntakeAmount.setText(NUMBER.format((int) animation.getAnimatedValue()));
        });
        animator.start();
        displayedWaterAmount = end;
    }

    private void springChip(View v, Runnable action) {
        v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(80)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(140)
                        .setInterpolator(new OvershootInterpolator(2f))
                        .withEndAction(action).start()).start();
    }

    private void triggerShakeError() {
        if (binding == null) return;
        TranslateAnimation shake = new TranslateAnimation(0, 10, 0, 0);
        shake.setDuration(500);
        shake.setInterpolator(new CycleInterpolator(5));
        binding.cardHydration.startAnimation(shake);
    }

    // --- Dialogs ---

    private AlertDialog plainDialog(View view) {
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext()).setView(view).setCancelable(true).create();
        if (dialog.getWindow() != null)
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        return dialog;
    }

    @SuppressLint("InflateParams")
    private void showCustomWaterDialog() {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_add_water, null);
        AlertDialog dialog = plainDialog(dialogView);
        EditText etAmount = dialogView.findViewById(R.id.etCustomAmount);
        dialogView.findViewById(R.id.btnCancel).setOnClickListener(v -> dialog.dismiss());
        dialogView.findViewById(R.id.btnAdd).setOnClickListener(v -> {
            // A very long number used to crash here; out-of-range amounts are refused instead.
            Integer amount = WholeNumber.parse(etAmount.getText(), 1, 5000);
            if (amount == null) {
                etAmount.setError(requireContext().getString(R.string.home_water_amount_range));
                return;
            }
            addWater(amount);
            dialog.dismiss();
        });
        dialog.show();
    }

    private void showSetGoalDialog() {
        DailyHealth day = host.today();
        if (day == null) return;
        GoalDialog.show(requireContext(), R.string.goal_water_title, R.string.goal_water_hint,
                R.drawable.ic_tb_pencil, R.color.lumen_hue_blue, R.color.lumen_wash_blue,
                String.valueOf(day.getWaterGoalMl()), false, R.string.home_goal_range,
                text -> WholeNumber.parse(text, 500, 7000),
                goal -> {
                    DailyHealth now = host.today();
                    if (now == null) return;
                    // The goal is a setting (yours) or on their record: today and every day after start from it.
                    now.setWaterGoalMl(goal);
                    show(now);
                    host.write(host.viewModel().setWaterGoal(requireContext(), now.getDate(), goal));
                });
    }

    @SuppressLint("InflateParams")
    private void resetHydration() {
        if (host.today() == null) return; // today's data has not loaded yet
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_reset_confirmation, null);
        AlertDialog dialog = plainDialog(dialogView);
        dialogView.findViewById(R.id.btnCancelReset).setOnClickListener(v -> dialog.dismiss());
        dialogView.findViewById(R.id.btnConfirmReset).setOnClickListener(v -> {
            DailyHealth day = host.today();
            if (day != null) {
                day.setWaterIntakeMl(0);
                goalReachedTriggered = false;
                show(day);
                host.write(host.viewModel().resetWater(day.getDate(), day.getWaterGoalMl()));
            }
            dialog.dismiss();
        });
        dialog.show();
    }

    private void showReminderChoices() {
        SharedPreferences prefs = requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        Context c = requireContext();
        String[] options = {c.getString(R.string.home_reminders_off_option), c.getString(R.string.home_reminders_30),
                c.getString(R.string.home_reminders_60), c.getString(R.string.home_reminders_120),
                c.getString(R.string.home_reminders_custom)};
        int[] predefinedIntervals = {0, 30, 60, 120};
        int currentInterval = prefs.getInt("water_reminder_interval", 0);
        int checkedItem = 4;
        for (int i = 0; i < predefinedIntervals.length; i++) {
            if (predefinedIntervals[i] == currentInterval) {
                checkedItem = i;
                break;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.home_water_reminders)
                .setSingleChoiceItems(options, checkedItem, (dialog, which) -> {
                    dialog.dismiss();
                    if (which < 4) {
                        int selectedInterval = predefinedIntervals[which];
                        prefs.edit().putInt("water_reminder_interval", selectedInterval).apply();
                        ReminderAlarms.changed(requireContext(), ReminderAlarms.Kind.WATER);
                        if (selectedInterval == 0) {
                            Toast.makeText(getContext(), R.string.home_reminders_off, Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(getContext(), c.getString(R.string.home_reminding_every,
                                    interval(c, selectedInterval)), Toast.LENGTH_SHORT).show();
                            ExactAlarmSheet.askOnce(getChildFragmentManager(), c);
                        }
                    } else {
                        showCustomReminderDialog(prefs);
                    }
                })
                .show();
    }

    private void showCustomReminderDialog(SharedPreferences prefs) {
        Context context = requireContext();
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER);
        int padding = (int) (24 * context.getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding / 2, padding, padding / 2);
        int textColorSecondary = ContextCompat.getColor(context, R.color.text_secondary);

        NumberPicker hourPicker = new NumberPicker(context);
        hourPicker.setMinValue(0);
        hourPicker.setMaxValue(24);
        hourPicker.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS); // no keyboard on tap
        TextView tvHours = new TextView(context);
        tvHours.setText(context.getString(R.string.home_reminder_hours_unit));
        tvHours.setPaddingRelative(padding / 4, 0, padding, 0);
        tvHours.setTextSize(16f);
        tvHours.setTextColor(textColorSecondary);

        NumberPicker minPicker = new NumberPicker(context);
        minPicker.setMinValue(0);
        minPicker.setMaxValue(59);
        minPicker.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        TextView tvMins = new TextView(context);
        tvMins.setText(context.getString(R.string.home_reminder_minutes_unit));
        tvMins.setPaddingRelative(padding / 4, 0, 0, 0);
        tvMins.setTextSize(16f);
        tvMins.setTextColor(textColorSecondary);

        layout.addView(hourPicker);
        layout.addView(tvHours);
        layout.addView(minPicker);
        layout.addView(tvMins);

        int currentTotalMins = prefs.getInt("water_reminder_interval", 0);
        hourPicker.setValue(currentTotalMins > 0 ? currentTotalMins / 60 : 1);
        minPicker.setValue(currentTotalMins > 0 ? currentTotalMins % 60 : 0);

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.home_reminder_custom_title)
                .setMessage(R.string.home_reminder_custom_message)
                .setView(layout)
                .setPositiveButton(R.string.home_save, (dialog, whichButton) -> {
                    int hours = hourPicker.getValue();
                    int minutes = minPicker.getValue();
                    int totalMinutes = (hours * 60) + minutes;
                    // At least 15 minutes, so reminders don't become spam.
                    if (totalMinutes >= 15 && totalMinutes <= 1440) {
                        prefs.edit().putInt("water_reminder_interval", totalMinutes).apply();
                        ReminderAlarms.changed(context, ReminderAlarms.Kind.WATER);
                        Toast.makeText(context, context.getString(R.string.home_reminding_every,
                                interval(context, totalMinutes)), Toast.LENGTH_SHORT).show();
                        ExactAlarmSheet.askOnce(getChildFragmentManager(), context);
                    } else {
                        Toast.makeText(context, R.string.home_reminder_too_short, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /**
     * "2 h", "45 min" or "1 h 30 min".
     */
    private static String interval(Context context, int minutes) {
        int h = minutes / 60;
        int m = minutes % 60;
        String hours = h > 0 ? context.getString(R.string.home_reminder_hours, h) : "";
        String mins = m > 0 ? context.getString(R.string.home_reminder_minutes, m) : "";
        return (hours + " " + mins).trim();
    }

    // --- Weekly chart ---

    /**
     * The last 7 calendar days, one bar each (a day without a log shows as empty).
     */
    private void loadWeek() {
        disposables.add(viewModel.getLastSevenDaysSync()
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(history -> {
                    if (binding == null) return;
                    showWeek(WaterWeek.of(history, LocalDate.now(), com.vitalflow.app.utils.Goals.water(requireContext())));
                }, e -> AppLog.error("HydrationSection", "Week not loaded", e)));
    }

    /** Which hydration view the person chose (vital_prefs, kept in backups). */
    private static final String KEY_TREND_VIEW = "hydration_trend_view";

    private void setUpWeekView() {
        android.content.SharedPreferences prefs = requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        boolean line = "line".equals(prefs.getString(KEY_TREND_VIEW, "drops"));
        binding.hydrationTrendView.check(line ? R.id.btnHydrationLine : R.id.btnHydrationDrops);
        binding.chartWeekly.setStyle(line ? com.vitalflow.app.ui.lumen.HydrationTrendView.Style.LINE
                : com.vitalflow.app.ui.lumen.HydrationTrendView.Style.DROPS);
        binding.hydrationTrendView.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked || binding == null) return;
            boolean isLine = id == R.id.btnHydrationLine;
            prefs.edit().putString(KEY_TREND_VIEW, isLine ? "line" : "drops").apply();
            binding.chartWeekly.setStyle(isLine ? com.vitalflow.app.ui.lumen.HydrationTrendView.Style.LINE
                    : com.vitalflow.app.ui.lumen.HydrationTrendView.Style.DROPS);
        });
    }

    private void showWeek(WaterWeek week) {
        Context c = requireContext();
        java.time.format.DateTimeFormatter weekday = java.time.format.DateTimeFormatter.ofPattern("EEE", java.util.Locale.getDefault());
        java.time.format.DateTimeFormatter longDay = java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d", java.util.Locale.getDefault());
        java.util.List<com.vitalflow.app.ui.lumen.HydrationTrendView.Day> days = new java.util.ArrayList<>();
        java.util.List<String> spoken = new java.util.ArrayList<>();
        for (WaterWeek.Day d : week.days()) {
            String label = d.today() ? c.getString(R.string.history_today_short) : d.date().format(weekday);
            days.add(new com.vitalflow.app.ui.lumen.HydrationTrendView.Day(d.percent(), d.reached(), d.today(), label));
            spoken.add(c.getString(R.string.home_hydration_day, d.date().format(longDay), litres(c, d.ml()),
                    litres(c, d.goalMl()), d.percent()));
        }
        binding.chartWeekly.setSpoken(spoken::get);
        binding.chartWeekly.setOnDaySelected(i -> {
            if (binding == null) return;
            binding.tvHydrationDay.setText(spoken.get(i));
            binding.tvHydrationDay.setVisibility(View.VISIBLE);
        });
        binding.chartWeekly.setData(days, c.getString(R.string.home_hydration_goal));
        binding.tvHydrationTrendSub.setText(week.average() == 0 ? c.getString(R.string.home_hydration_sub_none)
                : c.getResources().getQuantityString(R.plurals.home_hydration_sub, week.counted(), week.reached(), week.counted(),
                        litres(c, week.average())));
    }

    private static String litres(Context c, int ml) {
        java.text.NumberFormat f = java.text.NumberFormat.getNumberInstance(java.util.Locale.getDefault());
        f.setMinimumFractionDigits(1);
        f.setMaximumFractionDigits(1);
        return c.getString(R.string.home_hydration_litres, f.format(ml / 1000f));
    }
}
