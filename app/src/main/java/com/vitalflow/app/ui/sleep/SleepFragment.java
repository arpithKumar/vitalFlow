package com.vitalflow.app.ui.sleep;

import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.databinding.FragmentGoalHistoryBinding;
import com.vitalflow.app.reminders.HealthReminders;
import com.vitalflow.app.ui.meds.ExactAlarmSheet;
import com.vitalflow.app.ui.history.GoalHistory;
import com.vitalflow.app.ui.history.GoalHistoryFragment;
import com.vitalflow.app.ui.history.HistoryPeriod;
import com.vitalflow.app.ui.home.GoalDialog;
import com.vitalflow.app.ui.home.GoalHours;
import com.vitalflow.app.ui.home.Trend;
import com.vitalflow.app.ui.lumen.LumenPickers;
import com.vitalflow.app.ui.profile.SwitchRow;
import com.vitalflow.app.utils.Goals;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Sleep history: nights of a week or month against the sleep goal, logged here or from Health
 * Connect. Each night is stored on the morning it ended. Log sleep opens {@link LogSleepSheet};
 * the morning reminder is switched here and in Settings.
 */
@AndroidEntryPoint
public class SleepFragment extends GoalHistoryFragment {

    /** Open with the Log sleep sheet (the morning reminder's "Log sleep"). */
    public static final String ARG_LOG = "log";
    private static final String PICK_REMINDER = "sleep_reminder_time";

    @Override protected int title() { return R.string.sleep_title; }

    @Override protected int hero() { return R.drawable.bg_hero_waves_amber; }

    @Override protected int hue() { return R.color.lumen_hue_amber; }

    @Override protected int wash() { return R.color.lumen_wash_amber; }

    @Override protected int valueOf(DailyHealth day) { return Math.max(0, Trend.sleepMinutes(day.getSleepDuration())); }

    @Override protected int goal() { return Math.round(Goals.sleepHours(requireContext()) * 60); }

    @Override protected String format(int minutes) { return SleepNight.format(minutes); }

    @Override protected boolean todayGoing() { return false; }

    @Override protected String goalShort() {
        return getString(R.string.sleep_goal_hours_short, GoalHours.format(Goals.sleepHours(requireContext())));
    }

    @Override protected String subline(GoalHistory.Summary s, HistoryPeriod period, LocalDate today) {
        return getString(R.string.sleep_average, getResources().getQuantityString(R.plurals.sleep_goal_met_of, s.daysLogged(), s.daysMet(), s.daysLogged()));
    }

    @Override protected String dayDetail(GoalHistory.Point p, @Nullable DailyHealth day) {
        String date = p.date().format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()));
        if (!p.logged()) return getString(R.string.sleep_not_logged, date);
        String text;
        LocalTime start = day != null ? SleepNight.time(day.getSleepStart()) : null;
        LocalTime end = day != null ? SleepNight.time(day.getSleepEnd()) : null;
        if (start != null && end != null) {
            DateTimeFormatter time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault());
            text = getString(R.string.sleep_on_night_times, date, format(p.value()), start.format(time), end.format(time));
        } else {
            text = getString(R.string.sleep_on_night, date, format(p.value()));
        }
        return day != null && day.isSleepByUser() ? text + " · " + getString(R.string.sleep_by_you) : text;
    }

    @Override protected String[] middleStat(GoalHistory.Summary s, HistoryPeriod period) {
        return new String[]{String.valueOf(s.daysLogged()),
                getResources().getQuantityString(R.plurals.sleep_nights_logged, s.daysLogged())};
    }

    @Override protected void bindGoalRow(FragmentGoalHistoryBinding b) {
        b.tvHistoryGoalTitle.setText(R.string.sleep_goal_title);
        b.tvHistoryGoal.setText(getString(R.string.sleep_goal_value, GoalHours.format(Goals.sleepHours(requireContext()))));
        b.btnHistoryGoal.setOnClickListener(v -> GoalDialog.show(requireContext(), R.string.goal_sleep_title,
                R.string.goal_sleep_hint, R.drawable.ic_tb_moon, hue(), wash(),
                GoalHours.format(Goals.sleepHours(requireContext())), true, R.string.goal_sleep_range,
                GoalHours::parse,
                goal -> {
                    Goals.setSleepHours(requireContext(), goal);
                    if (binding != null) bindGoalRow(binding);
                    refresh();
                }));
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        FragmentGoalHistoryBinding b = binding;
        if (b == null) return;
        LumenPickers.dropStale(getChildFragmentManager(), PICK_REMINDER);
        b.btnLogSleep.setVisibility(View.VISIBLE);
        b.btnLogSleep.setOnClickListener(v -> openLog(null));
        b.rowSleepReminder.setVisibility(View.VISIBLE);
        SwitchRow.bind(b.rowSleepReminder, b.switchSleepReminder);
        b.switchSleepReminder.setChecked(HealthReminders.isOn(requireContext(), HealthReminders.Slot.SLEEP));
        b.switchSleepReminder.setOnCheckedChangeListener((s, on) -> {
            HealthReminders.setOn(requireContext(), HealthReminders.Slot.SLEEP, on);
            if (on) ExactAlarmSheet.askOnce(getChildFragmentManager(), requireContext());
            showReminderTime();
        });
        b.btnSleepReminderTime.setOnClickListener(v -> LumenPickers.time(requireContext(), getChildFragmentManager(),
                PICK_REMINDER, R.string.settings_sleep_reminder,
                HealthReminders.time(requireContext(), HealthReminders.Slot.SLEEP), t -> {
                    HealthReminders.setTime(requireContext(), HealthReminders.Slot.SLEEP, t);
                    showReminderTime();
                }));
        showReminderTime();
        // A day of the chart opens that night in the sheet too.
        Bundle args = getArguments();
        if (state == null && args != null && args.getBoolean(ARG_LOG)) {
            args.remove(ARG_LOG);
            openLog(null);
        }
    }

    private void showReminderTime() {
        FragmentGoalHistoryBinding b = binding;
        if (b == null) return;
        boolean on = HealthReminders.isOn(requireContext(), HealthReminders.Slot.SLEEP);
        b.btnSleepReminderTime.setVisibility(on ? View.VISIBLE : View.GONE);
        LocalTime t = HealthReminders.time(requireContext(), HealthReminders.Slot.SLEEP);
        String time = t.format(DateTimeFormatter.ofPattern(DateFormat.is24HourFormat(requireContext()) ? "HH:mm" : "h:mm a",
                Locale.getDefault()));
        b.btnSleepReminderTime.setText(getString(R.string.settings_remind_at, time));
    }

    private void openLog(@Nullable LocalDate evening) {
        if (getChildFragmentManager().isStateSaved() || getChildFragmentManager().findFragmentByTag(LogSleepSheet.TAG) != null) return;
        LogSleepSheet.forNight(evening).show(getChildFragmentManager(), LogSleepSheet.TAG);
    }

    /** "Log" or "Change" last night, by whether it has a figure. */
    @Override protected void onShown(LocalDate today, @Nullable DailyHealth todayRow) {
        FragmentGoalHistoryBinding b = binding;
        if (b == null) return;
        boolean logged = todayRow != null && valueOf(todayRow) > 0;
        b.btnLogSleep.setText(logged ? R.string.sleep_edit_last_night : R.string.sleep_log_last_night);
    }
}
