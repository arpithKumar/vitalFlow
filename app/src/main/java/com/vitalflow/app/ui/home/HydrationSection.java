package com.vitalflow.app.ui.home;

import android.animation.ObjectAnimator;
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

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.databinding.FragmentHomeBinding;
import com.vitalflow.app.utils.NotificationHelper;

import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** Water: the ring and amount, quick-add chips, goal, reset, reminders and the 7-day chart. */
final class HydrationSection extends HomeSection {

    /** The amount currently on screen, for smooth counting to a new value. */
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
        setupWeeklyGraph();
    }

    /** Shows today's water; animates when the amount changed from what is on screen. */
    void show(DailyHealth day) {
        if (binding == null) return;
        boolean animate = displayedWaterAmount != day.getWaterIntakeMl();
        int current = day.getWaterIntakeMl();
        int goal = day.getWaterGoalMl();

        if (animate) {
            animateTextCounter(displayedWaterAmount, current);
        } else {
            binding.tvIntakeAmount.setText(String.valueOf(current));
            displayedWaterAmount = current;
        }

        binding.progressHydration.setMax(goal);
        if (animate) {
            ObjectAnimator animation = ObjectAnimator.ofInt(binding.progressHydration, "progress",
                    binding.progressHydration.getProgress(), Math.min(current, goal));
            animation.setDuration(1000);
            animation.setInterpolator(new DecelerateInterpolator());
            animation.start();
        } else {
            binding.progressHydration.setProgress(Math.min(current, goal));
        }
        binding.waterDropView.setProgress((float) current, (float) goal, animate);
        binding.btnResetHydration.setVisibility(View.VISIBLE);

        if (current >= goal) {
            int extra = current - goal;
            binding.chipGoal.setText(extra > 0 ? "Goal Reached! (+" + extra + "ml)" : "Goal Reached!");
            binding.chipGoal.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary));
            binding.chipGoal.setChipIconResource(R.drawable.ic_check_circle);
            binding.chipGoal.setChipIconTint(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.primary)));
            binding.chipGoal.setClickable(false);
            if (!goalReachedTriggered && animate) {
                host.celebrate();
                host.header().earnStreak();
                goalReachedTriggered = true;
            }
        } else {
            binding.chipGoal.setText(MessageFormat.format("Goal: {0}ml", goal));
            binding.chipGoal.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_day_normal));
            binding.chipGoal.setChipIconResource(R.drawable.ic_edit);
            binding.chipGoal.setChipIconTint(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.chart_axis_text)));
            binding.chipGoal.setClickable(true);
        }
        loadWeek();
    }

    /** Adds water to today (chips, custom amount, voice log). */
    void addWater(int amount) {
        DailyHealth day = host.today();
        if (day == null || binding == null) return;
        int newTotal = day.getWaterIntakeMl() + amount;
        if (newTotal > day.getWaterGoalMl() + 2000) {
            triggerShakeError();
            Toast.makeText(getContext(), "Today's goal reached!", Toast.LENGTH_SHORT).show();
            return;
        }
        day.setWaterIntakeMl(newTotal);
        host.saveDay();
        playWaterSplash();
        binding.getRoot().performHapticFeedback(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private void animateTextCounter(int start, int end) {
        ValueAnimator animator = ValueAnimator.ofInt(start, end);
        animator.setDuration(1000);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(animation -> {
            if (binding != null) binding.tvIntakeAmount.setText(String.valueOf((int) animation.getAnimatedValue()));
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

    private void playWaterSplash() {
        if (binding == null) return;
        com.airbnb.lottie.LottieAnimationView splash = binding.lottieWaterSplash;
        splash.setVisibility(View.VISIBLE);
        splash.playAnimation();
        splash.addAnimatorListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator a) {
                // The view is held directly, so this is safe after the screen closed.
                splash.setVisibility(View.GONE);
                splash.removeAllAnimatorListeners();
            }
        });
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
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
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
                etAmount.setError("1-5000 ml");
                return;
            }
            addWater(amount);
            dialog.dismiss();
        });
        dialog.show();
    }

    @SuppressLint("InflateParams")
    private void showSetGoalDialog() {
        DailyHealth day = host.today();
        if (day == null) return;
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_set_goal, null);
        AlertDialog dialog = plainDialog(dialogView);
        EditText etGoal = dialogView.findViewById(R.id.etGoalAmount);
        etGoal.setText(String.valueOf(day.getWaterGoalMl()));
        dialogView.findViewById(R.id.btnCancel).setOnClickListener(v -> dialog.dismiss());
        dialogView.findViewById(R.id.btnSaveGoal).setOnClickListener(v -> {
            Integer goal = WholeNumber.parse(etGoal.getText(), 500, 7000);
            if (goal == null) {
                etGoal.setError("500-7000ml");
                return;
            }
            day.setWaterGoalMl(goal);
            host.saveDay();
            dialog.dismiss();
        });
        dialog.show();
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
                host.saveDay();
            }
            dialog.dismiss();
        });
        dialog.show();
    }

    private void showReminderChoices() {
        SharedPreferences prefs = requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        String[] options = {"Off (No Reminders)", "Every 30 Mins", "Every 1 Hour", "Every 2 Hours", "Custom..."};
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
                .setTitle("Water Reminders")
                .setSingleChoiceItems(options, checkedItem, (dialog, which) -> {
                    dialog.dismiss();
                    if (which < 4) {
                        int selectedInterval = predefinedIntervals[which];
                        prefs.edit().putInt("water_reminder_interval", selectedInterval).apply();
                        if (selectedInterval == 0) {
                            NotificationHelper.cancelReminders(requireContext());
                            Toast.makeText(getContext(), "Water reminders turned off", Toast.LENGTH_SHORT).show();
                        } else {
                            NotificationHelper.scheduleDailyReminder(requireContext(), selectedInterval);
                            String timeLabel = selectedInterval >= 60 ? (selectedInterval / 60) + " hours" : selectedInterval + " mins";
                            Toast.makeText(getContext(), "Reminding every " + timeLabel, Toast.LENGTH_SHORT).show();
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
        tvHours.setText(" hrs   ");
        tvHours.setTextSize(16f);
        tvHours.setTextColor(textColorSecondary);

        NumberPicker minPicker = new NumberPicker(context);
        minPicker.setMinValue(0);
        minPicker.setMaxValue(59);
        minPicker.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        TextView tvMins = new TextView(context);
        tvMins.setText(" mins");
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
                .setTitle("Custom Interval")
                .setMessage("Remind me to drink water every:")
                .setView(layout)
                .setPositiveButton("Save", (dialog, whichButton) -> {
                    int hours = hourPicker.getValue();
                    int minutes = minPicker.getValue();
                    int totalMinutes = (hours * 60) + minutes;
                    // At least 15 minutes, so reminders don't become spam.
                    if (totalMinutes >= 15 && totalMinutes <= 1440) {
                        prefs.edit().putInt("water_reminder_interval", totalMinutes).apply();
                        NotificationHelper.scheduleDailyReminder(context, totalMinutes);
                        String timeLabel = (hours > 0 ? hours + " hrs " : "") + (minutes > 0 ? minutes + " mins" : "");
                        Toast.makeText(context, "Reminding every " + timeLabel.trim(), Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(context, "Please pick a time of at least 15 mins.", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // --- Weekly chart ---

    private void setupWeeklyGraph() {
        if (binding == null) return;
        BarChart chart = binding.chartWeekly;
        chart.setDrawBarShadow(false);
        chart.setDrawValueAboveBar(false);
        chart.getDescription().setEnabled(false);
        chart.getLegend().setEnabled(false);
        chart.setPinchZoom(false);
        chart.setDoubleTapToZoomEnabled(false);
        chart.setScaleEnabled(false);
        chart.setExtraBottomOffset(10f);
        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setDrawAxisLine(false);
        xAxis.setTextColor(ContextCompat.getColor(requireContext(), R.color.chart_axis_text));
        xAxis.setTextSize(12f);
        xAxis.setGranularity(1f);
        chart.getAxisRight().setEnabled(false);
        chart.getAxisLeft().setEnabled(false);
        chart.getAxisLeft().setAxisMinimum(0f);
        chart.setNoDataText("Loading history...");
        chart.setNoDataTextColor(ContextCompat.getColor(requireContext(), R.color.primary));
    }

    /** The last 7 calendar days, one bar each (a day without a log shows as empty). */
    private void loadWeek() {
        disposables.add(viewModel.getLastSevenDaysSync()
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(history -> {
                    LocalDate today = LocalDate.now();
                    float[] values = Week.water(history, today);
                    List<BarEntry> entries = new ArrayList<>();
                    List<String> labels = new ArrayList<>();
                    List<LocalDate> days = Week.ending(today);
                    DateTimeFormatter dayName = DateTimeFormatter.ofPattern("EEE", Locale.getDefault());
                    for (int i = 0; i < 7; i++) {
                        entries.add(new BarEntry(i, values[i]));
                        labels.add(days.get(i).format(dayName));
                    }
                    showWeek(entries, labels);
                }, e -> AppLog.error("HydrationSection", "Week not loaded", e)));
    }

    private void showWeek(List<BarEntry> entries, List<String> labels) {
        if (binding == null) return;
        BarChart chart = binding.chartWeekly;
        if (chart.getData() != null && chart.getData().getDataSetCount() > 0) {
            BarDataSet set = (BarDataSet) chart.getData().getDataSetByIndex(0);
            set.setValues(entries);
            chart.getData().notifyDataChanged();
            chart.notifyDataSetChanged();
        } else {
            BarDataSet set = new BarDataSet(entries, "Hydration");
            set.setColor(ContextCompat.getColor(requireContext(), R.color.primary));
            set.setDrawValues(false);
            set.setHighLightAlpha(0);
            BarData data = new BarData(set);
            data.setBarWidth(0.5f);
            chart.setData(data);
        }
        chart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chart.invalidate();
        chart.animateY(1000);
    }
}
