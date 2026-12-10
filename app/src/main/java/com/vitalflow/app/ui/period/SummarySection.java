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
        showLengths(p);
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

    // --- Cycle length: the latest cycles against the usual range ---

    private void showLengths(CyclePrediction p) {
        List<CycleLengths.Bar> bars = CycleLengths.of(p.cycles);
        boolean any = !bars.isEmpty();
        binding.chartCycleLength.setVisibility(any ? View.VISIBLE : View.GONE);
        binding.tvCycleLengthDetail.setVisibility(any ? View.VISIBLE : View.GONE);
        binding.keyCycleLength.setVisibility(any ? View.VISIBLE : View.GONE);
        binding.tvCycleLengthEmpty.setVisibility(any ? View.GONE : View.VISIBLE);
        if (!any) return;
        DateTimeFormatter dayMonth = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault());
        String[] dates = new String[bars.size()];
        List<String> spoken = new ArrayList<>();
        for (int i = 0; i < bars.size(); i++) {
            CycleLengths.Bar b = bars.get(i);
            dates[i] = b.start().format(dayMonth);
            spoken.add(detail(b));
        }
        binding.chartCycleLength.setData(bars, dates, p.ownAverage ? p.averageLength : Float.NaN);
        binding.chartCycleLength.setContentDescription(getString(R.string.cycle_length_described, String.join("; ", spoken)));
        binding.chartCycleLength.setOnBarSelected(i -> showLengthDetail(bars.get(i)));
        showLengthDetail(bars.get(bars.size() - 1));
    }

    /** "Oct 14 – Nov 10 · 28 days · period 5 days", and a note when it is outside the usual range. */
    private void showLengthDetail(CycleLengths.Bar b) {
        if (binding == null) return;
        String text = detail(b);
        if (!CycleLengths.isUsual(b.lengthDays())) text += " · " + getString(R.string.cycle_length_outside);
        binding.tvCycleLengthDetail.setText(text);
    }

    private String detail(CycleLengths.Bar b) {
        DateTimeFormatter dayMonth = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault());
        String period = requireContext().getResources().getQuantityString(R.plurals.cycle_length_period, b.periodDays(), b.periodDays());
        return requireContext().getResources().getQuantityString(R.plurals.cycle_length_detail, b.lengthDays(),
                b.start().format(dayMonth), b.end().format(dayMonth), b.lengthDays(), period);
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
