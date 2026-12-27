package com.vitalflow.app.ui.period;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.chip.Chip;
import com.vitalflow.app.R;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.databinding.FragmentPeriodBinding;
import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** The wheel, the next period, the three figures, flow history, past cycles and symptom trends. */
final class SummarySection extends CycleSection {

    private static final int TOP_SYMPTOMS = 8;
    /** Washes for the symptom trend chips, most frequent first. */
    private static final int[] SYMPTOM_WASHES = {R.color.lumen_wash_magenta, R.color.lumen_wash_violet,
            R.color.lumen_wash_amber, R.color.lumen_wash_blue};

    private final CycleHistoryAdapter history = new CycleHistoryAdapter();

    @Nullable private CyclePrediction prediction;

    SummarySection(PeriodFragment host, FragmentPeriodBinding binding) {
        super(host, binding);
        binding.recyclerHistory.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.recyclerHistory.setAdapter(history);
        binding.btnLogPeriod.setOnClickListener(v -> {
            String today = DateKeys.today();
            // "Log period": a flow is chosen already, so Save is one tap.
            host.openLogSheet(Collections.singletonList(today), prediction != null ? prediction.logsByDate.get(today) : null,
                    PeriodEntry.Flow.MEDIUM);
        });
    }

    @Override
    void show(CyclePrediction p) {
        if (binding == null) return;
        prediction = p;
        boolean hasCycles = !p.cycles.isEmpty();
        binding.recyclerHistory.setVisibility(hasCycles ? View.VISIBLE : View.GONE);
        binding.layoutEmptyPeriod.setVisibility(hasCycles ? View.GONE : View.VISIBLE);
        history.setData(p.cycles);
        showWheel(p);
        showFigures(p);
        showHistory(p);
        showSymptoms(p);
    }

    // --- Wheel and next period ---

    private void showWheel(CyclePrediction p) {
        binding.wheelCycle.setDays(p.wheel(), p.wheelToday());
        binding.tvAverageNote.setVisibility(p.lastStart != null && !p.ownAverage ? View.VISIBLE : View.GONE);
        if (p.lastStart == null) {
            centre(getString(R.string.cycle_first_title), getString(R.string.cycle_first_note), "");
            binding.tvPrediction.setText(R.string.cycle_next_none);
            binding.btnLogPeriod.setVisibility(View.VISIBLE);
            return;
        }
        String date = monthDay(p.nextStart);
        if (p.phaseToday() == CyclePrediction.Phase.LATE) {
            int late = p.daysLate();
            String status = late == 0 ? getString(R.string.cycle_due_today)
                    : requireContext().getResources().getQuantityString(R.plurals.cycle_days_late, late, late);
            centre(getString(R.string.cycle_day, p.cycleDay), status, getString(R.string.cycle_late_expected, date));
            binding.tvPrediction.setText(R.string.cycle_next_late);
            binding.btnLogPeriod.setVisibility(View.VISIBLE);
            return;
        }
        CyclePrediction.Phase phase = p.phaseToday();
        centre(getString(R.string.cycle_day, p.cycleDay), getString(phaseName(phase)), getString(phaseNote(phase)));
        int until = p.daysUntilNext();
        String when = !p.ownAverage ? getString(R.string.cycle_next_around, date)
                : until == 1 ? getString(R.string.cycle_next_tomorrow, date)
                : requireContext().getResources().getQuantityString(R.plurals.cycle_next_in, until, date, until);
        SpannableStringBuilder line = new SpannableStringBuilder(getString(R.string.cycle_next_label)).append(' ');
        int start = line.length();
        line.append(when);
        line.setSpan(new ForegroundColorSpan(color(R.color.lumen_ink)), start, line.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        binding.tvPrediction.setText(line);
        binding.btnLogPeriod.setVisibility(View.GONE);
    }

    private void centre(String day, String phase, String note) {
        binding.tvWheelDay.setText(day);
        binding.tvWheelPhase.setText(phase);
        binding.tvWheelNote.setText(note);
        binding.tvWheelNote.setVisibility(note.isEmpty() ? View.GONE : View.VISIBLE);
        binding.wheelFrame.setContentDescription(note.isEmpty() ? day + ", " + phase : day + ", " + phase + ", " + note);
    }

    @StringRes
    static int phaseName(@Nullable CyclePrediction.Phase phase) {
        if (phase == null) return R.string.cycle_phase_follicular;
        return switch (phase) {
            case MENSTRUAL -> R.string.cycle_phase_menstrual;
            case FERTILE -> R.string.cycle_phase_fertile;
            case OVULATION -> R.string.cycle_phase_ovulation;
            case LUTEAL, LATE -> R.string.cycle_phase_luteal;
            default -> R.string.cycle_phase_follicular;
        };
    }

    @StringRes
    private static int phaseNote(@Nullable CyclePrediction.Phase phase) {
        if (phase == null) return R.string.cycle_note_follicular;
        return switch (phase) {
            case MENSTRUAL -> R.string.cycle_note_menstrual;
            case FERTILE -> R.string.cycle_note_fertile;
            case OVULATION -> R.string.cycle_note_ovulation;
            case LUTEAL, LATE -> R.string.cycle_note_luteal;
            default -> R.string.cycle_note_follicular;
        };
    }

    /** Period days (last period), average cycle, days until the next one. */
    private void showFigures(CyclePrediction p) {
        if (p.lastStart == null) {
            binding.tvStatPeriodDays.setText(R.string.cycle_stat_none);
            binding.tvStatAverage.setText(R.string.cycle_stat_none);
            binding.tvStatUntil.setText(R.string.cycle_stat_none);
            binding.tvStatUntilLabel.setText(R.string.cycle_stat_until);
            return;
        }
        binding.tvStatPeriodDays.setText(String.valueOf(p.periodDays()));
        binding.tvStatAverage.setText(String.valueOf(p.averageLength));
        // Counting down to the next period; once it's due, counting the days late ("0" on the day).
        int until = p.daysUntilNext();
        binding.tvStatUntil.setText(String.valueOf(until > 0 ? until : p.daysLate()));
        binding.tvStatUntilLabel.setText(until > 0 ? R.string.cycle_stat_until : R.string.cycle_stat_days_late);
    }

    /** "Nov 29" in the phone's current language. */
    private static String monthDay(LocalDate date) {
        return date.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()));
    }

    // --- Cycle history: a timeline or a trend, from two finished cycles ---

    /** Phone setting: the cycle history view last chosen (timeline or trend). */
    private static final String KEY_HISTORY_VIEW = "cycle_history_view";
    private static final String VIEW_TREND = "trend";

    @Nullable private CycleHistory cycleHistory;
    private List<CycleLengths.Bar> timelineBars = new ArrayList<>();

    private void showHistory(CyclePrediction p) {
        CycleHistory h = CycleHistory.of(p.cycles, p.today);
        cycleHistory = h;
        binding.layoutCycleHistoryEmpty.setVisibility(h.enough() ? View.GONE : View.VISIBLE);
        binding.tvCycleHistorySummary.setVisibility(h.enough() ? View.VISIBLE : View.GONE);
        binding.cycleHistoryView.setVisibility(h.enough() ? View.VISIBLE : View.GONE);
        if (!h.enough()) {
            for (View v : new View[]{binding.timelineCycles, binding.trendCycles, binding.tvCycleTrendNotYet,
                    binding.keyCycleTimeline, binding.keyCycleTrend, binding.tvCycleHistoryDetail}) {
                v.setVisibility(View.GONE);
            }
            int done = h.progress();
            binding.dotCycle1.setBackgroundTintList(ColorStateList.valueOf(color(done >= 1
                    ? R.color.lumen_hue_magenta : R.color.lumen_wash_magenta)));
            binding.dotCycle2.setBackgroundTintList(ColorStateList.valueOf(color(R.color.lumen_wash_magenta)));
            binding.tvCycleHistoryProgress.setText(getString(R.string.cycle_history_progress, done));
            return;
        }
        String range = h.usualLow() == h.usualHigh() ? null
                : getString(R.string.cycle_history_range, h.usualLow(), h.usualHigh());
        binding.tvCycleHistorySummary.setText(range == null
                ? requireContext().getResources().getQuantityString(R.plurals.cycle_history_summary_same, h.average(), h.average())
                : requireContext().getResources().getQuantityString(R.plurals.cycle_history_summary, h.average(), h.average(), range));
        showTimeline(h);
        showTrend(h, range);
        binding.cycleHistoryView.clearOnButtonCheckedListeners();
        binding.cycleHistoryView.check(VIEW_TREND.equals(prefs().getString(KEY_HISTORY_VIEW, ""))
                ? R.id.btnCycleTrend : R.id.btnCycleTimeline);
        binding.cycleHistoryView.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked) return;
            prefs().edit().putString(KEY_HISTORY_VIEW, id == R.id.btnCycleTrend ? VIEW_TREND : "timeline").apply();
            Motion.swap(binding.cycleContent);
            showChosenView();
            if (id == R.id.btnCycleTrend) binding.trendCycles.playIn();
            else binding.timelineCycles.playIn();
        });
        showChosenView();
    }

    private android.content.SharedPreferences prefs() {
        return requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
    }

    private void showChosenView() {
        if (binding == null || cycleHistory == null) return;
        boolean trend = binding.cycleHistoryView.getCheckedButtonId() == R.id.btnCycleTrend;
        boolean ready = cycleHistory.trendReady();
        binding.timelineCycles.setVisibility(trend ? View.GONE : View.VISIBLE);
        binding.keyCycleTimeline.setVisibility(trend ? View.GONE : View.VISIBLE);
        binding.trendCycles.setVisibility(trend && ready ? View.VISIBLE : View.GONE);
        binding.keyCycleTrend.setVisibility(trend && ready ? View.VISIBLE : View.GONE);
        binding.tvCycleTrendNotYet.setVisibility(trend && !ready ? View.VISIBLE : View.GONE);
        binding.tvCycleHistoryDetail.setVisibility(View.GONE);
    }

    private void showTimeline(CycleHistory h) {
        DateTimeFormatter dayMonth = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault());
        List<CycleTimelineView.Row> rows = new ArrayList<>();
        List<String> spoken = new ArrayList<>();
        timelineBars = h.newestFirst();
        CycleHistory.Current now = h.current();
        boolean anyDiffers = false;
        if (now != null) {
            rows.add(new CycleTimelineView.Row(getString(R.string.cycle_history_now, now.start().format(dayMonth)),
                    now.day(), now.periodDays(), getString(R.string.cycle_history_day_now, now.day()), true, false));
            spoken.add(currentDetail(now));
        }
        for (CycleLengths.Bar b : timelineBars) {
            boolean differs = h.differs(b.lengthDays());
            anyDiffers |= differs;
            rows.add(new CycleTimelineView.Row(b.start().format(dayMonth), b.lengthDays(), b.periodDays(),
                    getString(R.string.cycle_history_days, b.lengthDays()), false, differs));
            spoken.add(detail(b, differs));
        }
        binding.keyCycleTimelineDiffers.setVisibility(anyDiffers ? View.VISIBLE : View.GONE);
        binding.timelineCycles.setData(rows, h.average(), spoken);
        binding.timelineCycles.setContentDescription(getString(R.string.cycle_history_described, String.join("; ", spoken)));
        binding.timelineCycles.setOnRowSelected(i -> showDetail(spoken.get(i)));
    }

    private void showTrend(CycleHistory h, @Nullable String range) {
        if (!h.trendReady()) return;
        DateTimeFormatter month = DateTimeFormatter.ofPattern("MMM", Locale.getDefault());
        List<CycleLengths.Bar> bars = h.finished();
        String[] dates = new String[bars.size()];
        List<Boolean> differs = new ArrayList<>();
        List<String> spoken = new ArrayList<>();
        boolean anyDiffers = false;
        for (int i = 0; i < bars.size(); i++) {
            CycleLengths.Bar b = bars.get(i);
            dates[i] = b.start().format(month);
            boolean off = h.differs(b.lengthDays());
            anyDiffers |= off;
            differs.add(off);
            spoken.add(detail(b, off));
        }
        binding.keyCycleTrendDiffers.setVisibility(anyDiffers ? View.VISIBLE : View.GONE);
        binding.trendCycles.setData(bars, dates, differs, h.usualLow(), h.usualHigh(),
                range != null ? getString(R.string.cycle_history_usual_band) : null, spoken);
        binding.trendCycles.setContentDescription(getString(R.string.cycle_history_described, String.join("; ", spoken)));
        binding.trendCycles.setOnDotSelected(i -> showDetail(spoken.get(i)));
    }

    private void showDetail(String text) {
        if (binding == null) return;
        binding.tvCycleHistoryDetail.setText(text);
        binding.tvCycleHistoryDetail.setVisibility(View.VISIBLE);
    }

    /** "Oct 14 – Nov 10 · 28 days · period 5 days", and a note when it is off the usual range. */
    private String detail(CycleLengths.Bar b, boolean differs) {
        DateTimeFormatter dayMonth = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault());
        String period = requireContext().getResources().getQuantityString(R.plurals.cycle_length_period, b.periodDays(), b.periodDays());
        String text = requireContext().getResources().getQuantityString(R.plurals.cycle_length_detail, b.lengthDays(),
                b.start().format(dayMonth), b.end().format(dayMonth), b.lengthDays(), period);
        return differs ? text + " · " + getString(R.string.cycle_history_differs) : text;
    }

    private String currentDetail(CycleHistory.Current now) {
        DateTimeFormatter dayMonth = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault());
        String period = requireContext().getResources().getQuantityString(R.plurals.cycle_length_period,
                now.periodDays(), now.periodDays());
        return getString(R.string.cycle_history_current_detail, now.start().format(dayMonth), now.day(), period);
    }

    // --- Symptom trends: most logged first ---

    private void showSymptoms(CyclePrediction p) {
        binding.chipGroupSymptoms.removeAllViews();
        List<CyclePrediction.SymptomCount> top =
                CyclePrediction.topSymptoms(new ArrayList<>(p.logsByDate.values()), TOP_SYMPTOMS);
        binding.tvSymptomsEmpty.setVisibility(top.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < top.size(); i++) {
            CyclePrediction.SymptomCount s = top.get(i);
            Chip chip = (Chip) inflater.inflate(R.layout.item_wash_chip, binding.chipGroupSymptoms, false);
            chip.setText(getString(R.string.cycle_symptom_count, PeriodSymptom.label(requireContext(), s.name()), s.count()));
            chip.setChipBackgroundColor(ColorStateList.valueOf(color(SYMPTOM_WASHES[i % SYMPTOM_WASHES.length])));
            binding.chipGroupSymptoms.addView(chip);
        }
    }

    private String getString(@StringRes int res, Object... args) {
        return requireContext().getString(res, args);
    }

    private int color(int res) {
        return ContextCompat.getColor(requireContext(), res);
    }
}
