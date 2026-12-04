package com.vitalflow.app.ui.period;

import android.animation.ObjectAnimator;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.github.mikephil.charting.animation.Easing;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.AxisBase;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.formatter.ValueFormatter;
import com.google.android.material.chip.Chip;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.databinding.FragmentPeriodBinding;
import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Today in the cycle, the summary bar, the next-period line, the flow chart, symptoms and past periods. */
final class SummarySection extends CycleSection {

    private final CycleHistoryAdapter history = new CycleHistoryAdapter();

    SummarySection(PeriodFragment host, FragmentPeriodBinding binding) {
        super(host, binding);
        binding.recyclerHistory.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.recyclerHistory.setAdapter(history);
        setupChart();
    }

    @Override
    void show(CyclePrediction p) {
        if (binding == null) return;
        boolean hasCycles = !p.cycles.isEmpty();
        binding.tvHistoryTitleCycle.setVisibility(hasCycles ? View.VISIBLE : View.GONE);
        binding.recyclerHistory.setVisibility(hasCycles ? View.VISIBLE : View.GONE);
        binding.layoutEmptyPeriod.setVisibility(hasCycles ? View.GONE : View.VISIBLE);
        history.setData(p.cycles);
        showPrediction(p);
        showChart(p.flowLogs);
        showSymptoms(p);
    }

    private void showPrediction(CyclePrediction p) {
        if (p.lastStart == null) {
            binding.tvPrediction.setText("Next Period: Log data to calculate");
            binding.tvDayCount.setText("Day\n--");
            binding.tvCycleStatus.setText("Log your first period");
            binding.tvCycleStatus.setVisibility(View.VISIBLE);
            binding.progressCycle.setProgress(0);
            binding.tvSummaryFlowDays.setText("--");
            binding.tvSummaryAvgCycle.setText("--");
            binding.tvSummaryNextIn.setText("--");
            binding.cardTodayInCycle.setVisibility(View.GONE);
            return;
        }
        int day = p.cycleDay;
        int avg = p.averageLength;
        binding.tvPrediction.setText("Next Period: ~"
                + p.nextStart.format(DateTimeFormatter.ofPattern("MMM dd", Locale.getDefault())) + " (Avg " + avg + " days)");
        binding.tvCycleStatus.setText(day > avg ? "Cycle Day " + day + " (Late)" : "Period in " + (avg - day) + " days");
        binding.tvCycleStatus.setVisibility(View.VISIBLE);
        binding.tvDayCount.setText("Day\n" + day);
        binding.progressCycle.setMax(avg);
        ObjectAnimator progress = ObjectAnimator.ofInt(binding.progressCycle, "progress", 0, Math.min(day, avg));
        progress.setDuration(1000);
        progress.setInterpolator(new DecelerateInterpolator());
        progress.start();

        int lastDuration = p.cycles.get(0).durationDays();
        binding.tvSummaryFlowDays.setText(String.valueOf(lastDuration > 0 ? lastDuration : CyclePrediction.DEFAULT_PERIOD_DAYS));
        binding.tvSummaryAvgCycle.setText(String.valueOf(avg));
        int untilNext = p.daysUntilNext();
        binding.tvSummaryNextIn.setText(untilNext > 0 ? String.valueOf(untilNext) : "Late");
        showToday(p);
    }

    /** "Today in cycle": the same estimates as the calendar (it used a fixed 28-day template). */
    private void showToday(CyclePrediction p) {
        CyclePrediction.Phase phase = p.phaseToday();
        if (phase == null) {
            binding.cardTodayInCycle.setVisibility(View.GONE);
            return;
        }
        String name, note;
        switch (phase) {
            case MENSTRUAL:
                name = "Menstrual Phase";
                note = "Rest & recover 🌸";
                break;
            case FOLLICULAR:
                name = "Follicular Phase";
                note = "Energy rising ⚡";
                break;
            case FERTILE:
                name = "Fertile window (estimate)";
                note = "Estimated from your past cycles";
                break;
            case OVULATION:
                name = "Ovulation (estimate)";
                note = "Estimated from your past cycles";
                break;
            case LUTEAL:
                name = "Luteal Phase";
                note = "Wind down 🍂";
                break;
            default:
                name = "Late Cycle";
                note = "Period may be due 📅";
                break;
        }
        binding.cardTodayInCycle.setVisibility(View.VISIBLE);
        binding.tvTodayCycleDay.setText("Day " + p.cycleDay);
        binding.tvTodayCyclePhase.setText(name);
        binding.tvTodayCycleDesc.setText(note);
    }

    // --- Flow chart: the last 7 flow days ---

    private void setupChart() {
        LineChart chart = binding.chartCycle;
        chart.setDrawGridBackground(false);
        chart.getDescription().setEnabled(false);
        chart.getLegend().setEnabled(false);
        XAxis x = chart.getXAxis();
        x.setPosition(XAxis.XAxisPosition.BOTTOM);
        x.setDrawGridLines(false);
        x.setGranularity(1f);
        x.setTextColor(ContextCompat.getColor(requireContext(), R.color.chart_axis_text));
        YAxis y = chart.getAxisLeft();
        y.setEnabled(true);
        y.setDrawGridLines(true);
        y.setAxisMinimum(0f);
        y.setAxisMaximum(4f);
        y.setLabelCount(5, true);
        y.setGranularity(1f);
        y.setValueFormatter(new ValueFormatter() {
            @Override
            public String getAxisLabel(float value, AxisBase axis) {
                if (value == 1f) return "Light";
                if (value == 2f) return "Medium";
                if (value == 3f) return "Heavy";
                return "";
            }
        });
        chart.getAxisRight().setEnabled(false);
        chart.setNoDataText("Log flow to see intensity wave");
        chart.setTouchEnabled(false);
    }

    private void showChart(List<PeriodLog> flowLogs) {
        LineChart chart = binding.chartCycle;
        if (flowLogs.isEmpty()) {
            // Clear old data, so deleted logs don't stay on the chart.
            chart.clear();
            return;
        }
        List<Entry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        DateTimeFormatter dayMonth = DateTimeFormatter.ofPattern("dd/MM", Locale.getDefault());
        for (int i = Math.max(0, flowLogs.size() - 7); i < flowLogs.size(); i++) {
            PeriodLog log = flowLogs.get(i);
            entries.add(new Entry(entries.size(), log.flowIntensity));
            LocalDate d = DateKeys.parseDay(log.date);
            labels.add(d != null ? d.format(dayMonth) : "?");
        }
        int color = ContextCompat.getColor(requireContext(), R.color.icon_ai_insight);
        LineDataSet set = new LineDataSet(entries, "Intensity");
        set.setColor(color);
        set.setLineWidth(3f);
        set.setCircleColor(color);
        set.setCircleRadius(5f);
        set.setDrawCircleHole(true);
        set.setCircleHoleColor(ContextCompat.getColor(requireContext(), R.color.chart_circle_hole));
        set.setDrawValues(false);
        set.setMode(LineDataSet.Mode.CUBIC_BEZIER);
        set.setDrawFilled(true);
        set.setFillColor(color);
        set.setFillAlpha(40);
        chart.setData(new LineData(set));
        chart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chart.getXAxis().setLabelCount(labels.size());
        chart.animateY(1200, Easing.EaseInOutCubic);
    }

    // --- Symptoms: most logged first, darker when more frequent ---

    private void showSymptoms(CyclePrediction p) {
        binding.chipGroupSymptoms.removeAllViews();
        for (CyclePrediction.SymptomCount s : CyclePrediction.topSymptoms(new ArrayList<>(p.logsByDate.values()), 8)) {
            Chip chip = new Chip(requireContext());
            chip.setText(s.name() + " (" + s.count() + ")");
            int background, text;
            if (s.count() >= 5) {
                background = R.color.bg_day_ovulation;
                text = R.color.text_day_ovulation;
                chip.setTypeface(null, Typeface.BOLD);
            } else if (s.count() >= 3) {
                background = R.color.bg_day_ovulation;
                text = R.color.accent_purple;
            } else if (s.count() == 2) {
                background = R.color.chip_bg_unselected;
                text = R.color.accent_purple;
            } else {
                background = R.color.pink_100;
                text = R.color.icon_ai_insight;
            }
            chip.setChipBackgroundColor(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), background)));
            chip.setTextColor(ContextCompat.getColor(requireContext(), text));
            chip.setClickable(false);
            chip.setCheckable(false);
            binding.chipGroupSymptoms.addView(chip);
        }
    }
}
