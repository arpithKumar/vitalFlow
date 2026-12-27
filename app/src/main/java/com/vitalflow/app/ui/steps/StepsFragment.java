package com.vitalflow.app.ui.steps;

import android.view.View;

import androidx.annotation.Nullable;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.databinding.FragmentGoalHistoryBinding;
import com.vitalflow.app.ui.history.GoalHistory;
import com.vitalflow.app.ui.history.GoalHistoryFragment;
import com.vitalflow.app.ui.history.HistoryPeriod;
import com.vitalflow.app.ui.home.GoalDialog;
import com.vitalflow.app.ui.home.WholeNumber;
import com.vitalflow.app.ui.lumen.GoalBarsView;
import com.vitalflow.app.utils.Goals;
import com.vitalflow.app.utils.HealthConnectManager;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dagger.hilt.android.AndroidEntryPoint;

/** Steps history: a day by hour (with Health Connect), a week or a month against the step goal. */
@AndroidEntryPoint
public class StepsFragment extends GoalHistoryFragment {

    @Override protected int title() { return R.string.steps_title; }

    @Override protected int hero() { return R.drawable.bg_hero_waves_green; }

    @Override protected int hue() { return R.color.lumen_hue_green; }

    @Override protected int wash() { return R.color.lumen_wash_green; }

    @Override protected int valueOf(DailyHealth day) { return Math.max(0, day.getStepCount()); }

    @Override protected int goal() { return Goals.steps(requireContext()); }

    @Override protected String format(int value) {
        return NumberFormat.getIntegerInstance(Locale.getDefault()).format(value);
    }

    @Override protected String goalShort() {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.getDefault());
        f.setMaximumFractionDigits(1);
        return getString(R.string.steps_goal_short_text, f.format(goal() / 1000f));
    }

    @Override protected String subline(GoalHistory.Summary s, HistoryPeriod period, LocalDate today) {
        return getString(R.string.steps_average, metText(s));
    }

    private String metText(GoalHistory.Summary s) {
        return getResources().getQuantityString(R.plurals.history_goal_met_of, s.daysCounted(), s.daysMet(), s.daysCounted());
    }

    @Override protected String dayDetail(GoalHistory.Point p, @Nullable DailyHealth day) {
        String date = p.date().format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()));
        return p.logged() ? getString(R.string.steps_on_day, date, format(p.value()))
                : getString(R.string.steps_not_logged, date);
    }

    @Override protected String[] middleStat(GoalHistory.Summary s, HistoryPeriod period) {
        boolean week = period.kind() == HistoryPeriod.Kind.WEEK;
        int label = offset == 0 ? (week ? R.string.history_this_week : R.string.history_this_month)
                : (week ? R.string.history_in_week : R.string.history_in_month);
        return new String[]{format((int) Math.min(Integer.MAX_VALUE, s.total())), getString(label)};
    }

    @Override protected void bindGoalRow(FragmentGoalHistoryBinding b) {
        b.tvHistoryGoalTitle.setText(R.string.steps_goal_title);
        b.tvHistoryGoal.setText(getString(R.string.steps_goal_value, format(goal())));
        b.btnHistoryGoal.setOnClickListener(v -> GoalDialog.show(requireContext(), R.string.goal_steps_title,
                R.string.goal_steps_hint, R.drawable.ic_tb_walk, hue(), wash(), String.valueOf(goal()), false,
                R.string.goal_steps_range, text -> WholeNumber.parse(text, 1_000, 50_000),
                goal -> {
                    Goals.setSteps(requireContext(), goal);
                    if (binding != null) bindGoalRow(binding);
                    refresh();
                }));
    }

    @Override protected boolean hasDayView() { return true; }

    /** Today's (or an earlier day's) steps by hour from Health Connect; the total alone without it. */
    @Override protected void showDay(LocalDate day, @Nullable DailyHealth row) {
        FragmentGoalHistoryBinding b = binding;
        if (b == null) return;
        int total = row != null ? valueOf(row) : 0;
        b.tvHistoryBig.setText(format(total));
        b.tvHistorySub.setText(getString(R.string.steps_today_of, format(goal())));
        b.chartHistory.setVisibility(View.INVISIBLE);
        b.tvHistoryHourlyHint.setVisibility(View.GONE);
        new HealthConnectManager(requireContext()).readStepsByHour(day, hours -> {
            FragmentGoalHistoryBinding now = binding;
            if (now == null || kind != View3.DAY) return kotlin.Unit.INSTANCE;
            if (hours == null) {
                now.chartHistory.setVisibility(View.GONE);
                now.tvHistoryHourlyHint.setVisibility(View.VISIBLE);
            } else {
                showHours(now, day, hours);
            }
            return kotlin.Unit.INSTANCE;
        });
    }

    private void showHours(FragmentGoalHistoryBinding b, LocalDate day, long[] hours) {
        boolean today = day.equals(LocalDate.now());
        int nowHour = LocalTime.now().getHour();
        List<GoalBarsView.Bar> bars = new ArrayList<>();
        String[] labels = new String[24];
        DateTimeFormatter hourFormat = DateTimeFormatter.ofPattern("h a", Locale.getDefault());
        List<String> spoken = new ArrayList<>();
        for (int h = 0; h < 24; h++) {
            int value = (int) Math.min(Integer.MAX_VALUE, hours[h]);
            bars.add(new GoalBarsView.Bar(value, value > 0, true, today && h == nowHour));
            String time = LocalTime.of(h, 0).format(hourFormat);
            labels[h] = h % 6 == 0 ? time : "";
            spoken.add(getString(R.string.steps_on_hour, time, format(value)));
        }
        b.chartHistory.setSpoken(spoken::get);
        b.chartHistory.setOnBarSelected(i -> {
            if (binding == null) return;
            binding.tvHistorySelected.setText(spoken.get(i));
            binding.tvHistorySelected.setVisibility(View.VISIBLE);
        });
        b.chartHistory.setData(bars, labels, 0, null, -1);
        b.chartHistory.setVisibility(View.VISIBLE);
    }
}
