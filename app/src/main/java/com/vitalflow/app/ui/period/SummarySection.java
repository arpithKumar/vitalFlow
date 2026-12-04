package com.vitalflow.app.ui.period;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.TextViewCompat;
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
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Today in the cycle, the summary bar, the next-period line, the flow chart, symptoms and past periods. */
final class SummarySection extends CycleSection {

    private final CycleHistoryAdapter history = new CycleHistoryAdapter();

    @Nullable private CyclePrediction prediction;

    SummarySection(PeriodFragment host, FragmentPeriodBinding binding) {
        super(host, binding);
        binding.recyclerHistory.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.recyclerHistory.setAdapter(history);
        binding.btnLogPeriod.setOnClickListener(v -> {
            String today = DateKeys.today();
            host.openLogSheet(Collections.singletonList(today), prediction != null ? prediction.logsByDate.get(today) : null);
        });
        setupChart();
    }

    @Override
    void show(CyclePrediction p) {
        if (binding == null) return;
        prediction = p;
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
            binding.tvSummaryFlowDays.setText("--");
            binding.tvSummaryAvgCycle.setText("--");
            binding.tvSummaryNextIn.setText("--");
            showFirstPeriodCard();
            return;
        }
        int avg = p.averageLength;
        binding.tvPrediction.setText("Next Period: ~" + monthDay(p.nextStart) + " (Avg " + avg + " days)");
        int lastDuration = p.cycles.get(0).durationDays();
        binding.tvSummaryFlowDays.setText(String.valueOf(lastDuration > 0 ? lastDuration : CyclePrediction.DEFAULT_PERIOD_DAYS));
        binding.tvSummaryAvgCycle.setText(String.valueOf(avg));
        int untilNext = p.daysUntilNext();
        binding.tvSummaryNextIn.setText(untilNext > 0 ? String.valueOf(untilNext) : "Late");
        if (p.phaseToday() == CyclePrediction.Phase.LATE) showLateCard(p);
        else showTodayCard(p);
    }

    /** Where today falls in the cycle (same estimates as the calendar) and when the next period is due. */
    private void showTodayCard(CyclePrediction p) {
        String name, note;
        switch (p.phaseToday()) {
            case MENSTRUAL:
                name = "Menstrual phase";
                note = "Rest & recover 🌸";
                break;
            case FOLLICULAR:
                name = "Follicular phase";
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
            default:
                name = "Luteal phase";
                note = "Wind down 🍂";
                break;
        }
        int day = p.cycleDay;
        int until = p.daysUntilNext();
        styleCard(false);
        binding.tvTodayCycleDay.setText(p.ownAverage ? "Day " + day + " of " + p.averageLength : "Day " + day + " of your cycle");
        binding.tvTodayCyclePhase.setText(name);
        binding.tvTodayCycleDesc.setText(note);
        showProgress(day, p.averageLength);
        String date = monthDay(p.nextStart);
        binding.tvTodayCycleNext.setText(!p.ownAverage ? "Next period around " + date
                : until == 1 ? "Next period expected tomorrow (" + date + ")"
                : "Next period in about " + until + " days (" + date + ")");
        binding.tvTodayCycleNote.setVisibility(p.ownAverage ? View.GONE : View.VISIBLE);
        binding.btnLogPeriod.setVisibility(View.GONE);
    }

    /** The expected start has passed: say how late, and ask whether a period went unlogged. */
    private void showLateCard(CyclePrediction p) {
        int late = p.daysLate();
        styleCard(true);
        binding.tvTodayCycleDay.setText("Day " + p.cycleDay + " of your cycle");
        binding.tvTodayCyclePhase.setText(late == 0 ? "Period due today" : late == 1 ? "1 day late" : late + " days late");
        binding.tvTodayCycleDesc.setText("Expected " + monthDay(p.nextStart));
        showProgress(1, 1);
        binding.tvTodayCycleNext.setText("Did your period start? Logging it keeps predictions right.");
        binding.tvTodayCycleNote.setVisibility(p.ownAverage ? View.GONE : View.VISIBLE);
        binding.btnLogPeriod.setVisibility(View.VISIBLE);
    }

    /** Nothing logged yet: invite the first log. */
    private void showFirstPeriodCard() {
        styleCard(false);
        binding.tvTodayCycleDay.setText("Cycle tracking");
        binding.tvTodayCyclePhase.setText("Log your first period");
        binding.tvTodayCycleDesc.setText("Or press and hold on the calendar to log several days");
        binding.progressTodayCycle.setVisibility(View.GONE);
        binding.tvTodayCycleNext.setVisibility(View.GONE);
        binding.tvTodayCycleNote.setVisibility(View.GONE);
        binding.btnLogPeriod.setVisibility(View.VISIBLE);
    }

    private void showProgress(int day, int length) {
        binding.progressTodayCycle.setVisibility(View.VISIBLE);
        binding.tvTodayCycleNext.setVisibility(View.VISIBLE);
        binding.progressTodayCycle.setMax(Math.max(1, length));
        binding.progressTodayCycle.setProgressCompat(Math.min(day, length), true);
    }

    private void styleCard(boolean late) {
        int bg = color(late ? R.color.cycle_late_bg : R.color.cycle_card_bg);
        int title = color(late ? R.color.cycle_late_title : R.color.cycle_card_title);
        int text = color(late ? R.color.cycle_late_text : R.color.cycle_card_text);
        int fill = color(late ? R.color.cycle_late_fill : R.color.cycle_card_fill);
        binding.cardTodayInCycle.setCardBackgroundColor(bg);
        binding.tvTodayCyclePhase.setTextColor(title);
        binding.tvTodayCycleNext.setTextColor(title);
        binding.tvTodayCycleDay.setTextColor(text);
        binding.tvTodayCycleDesc.setTextColor(text);
        binding.tvTodayCycleNote.setTextColor(text);
        TextViewCompat.setCompoundDrawableTintList(binding.tvTodayCycleNote, ColorStateList.valueOf(text));
        binding.progressTodayCycle.setIndicatorColor(fill);
        binding.progressTodayCycle.setTrackColor(color(late ? R.color.cycle_late_track : R.color.cycle_card_track));
        binding.btnLogPeriod.setBackgroundTintList(ColorStateList.valueOf(fill));
    }

    /** "Nov 29" in the phone's current language. */
    private static String monthDay(LocalDate date) {
        return date.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()));
    }

    private int color(int res) {
        return ContextCompat.getColor(requireContext(), res);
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
