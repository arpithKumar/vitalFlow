package com.vitalflow.app.ui.period;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.databinding.ItemCalendarDayBinding;
import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * The month grid: 6 weeks starting on Sunday. Logged flow is filled by intensity; ovulation and the
 * fertile window are estimates; a predicted period is a dashed outline (like the legend).
 */
final class CycleCalendarAdapter extends RecyclerView.Adapter<CycleCalendarAdapter.Holder> {

    private YearMonth month = YearMonth.now();
    private final List<LocalDate> days = new ArrayList<>();
    @Nullable private CyclePrediction prediction;
    private Set<LocalDate> selected = Collections.emptySet();

    CycleCalendarAdapter() {
        showMonth(month);
    }

    YearMonth month() {
        return month;
    }

    void showMonth(YearMonth month) {
        this.month = month;
        days.clear();
        LocalDate first = month.atDay(1);
        LocalDate start = first.minusDays(first.getDayOfWeek().getValue() % 7); // back to Sunday
        for (int i = 0; i < 42; i++) days.add(start.plusDays(i));
        notifyItemRangeChanged(0, days.size());
    }

    void showPrediction(CyclePrediction prediction) {
        this.prediction = prediction;
        notifyItemRangeChanged(0, days.size());
    }

    /** The days being selected by a drag; only cells that changed are redrawn. */
    void showSelection(Set<LocalDate> selection) {
        Set<LocalDate> before = selected;
        selected = selection;
        for (int i = 0; i < days.size(); i++) {
            if (before.contains(days.get(i)) != selection.contains(days.get(i))) notifyItemChanged(i);
        }
    }

    @Nullable
    LocalDate dayAt(int position) {
        return position >= 0 && position < days.size() ? days.get(position) : null;
    }

    /** Days of this month between two cells (either order); days of other months are left out. */
    java.util.Set<LocalDate> range(int from, int to) {
        java.util.Set<LocalDate> range = new java.util.HashSet<>();
        for (int i = Math.min(from, to); i <= Math.max(from, to) && i < days.size(); i++) {
            if (YearMonth.from(days.get(i)).equals(month)) range.add(days.get(i));
        }
        return range;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemCalendarDayBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        ItemCalendarDayBinding b = holder.binding;
        Context ctx = b.getRoot().getContext();
        LocalDate day = days.get(position);
        b.tvDayNumber.setText(String.valueOf(day.getDayOfMonth()));

        // Reset (cells are reused)
        b.viewBackground.setBackgroundResource(R.drawable.bg_heatmap_square);
        b.viewBackground.setBackgroundTintList(tint(ctx, R.color.surface_variant));
        b.tvDayNumber.setTextColor(ContextCompat.getColor(ctx, R.color.text_day_normal));
        b.viewSymptomDot.setVisibility(View.GONE);
        b.viewSelectionBorder.setVisibility(View.GONE);
        b.viewTodayRing.setVisibility(View.GONE);

        if (!YearMonth.from(day).equals(month)) {
            b.tvDayNumber.setTextColor(ContextCompat.getColor(ctx, R.color.text_day_other_month));
            b.viewBackground.setBackgroundTintList(tint(ctx, R.color.app_surface));
            return;
        }

        CyclePrediction p = prediction;
        PeriodLog log = p != null ? p.logsByDate.get(DateKeys.day(day)) : null;
        boolean flow = log != null && log.isFlow;
        boolean predicted = p != null && p.predicted.contains(day);

        // Phase colours (estimates) on days that are not a period day
        if (p != null && !flow && !predicted && p.showsPhase(day)) {
            CyclePrediction.Phase phase = p.phase(day);
            if (phase == CyclePrediction.Phase.FOLLICULAR) b.viewBackground.setBackgroundTintList(tint(ctx, R.color.bg_insight_info));
            else if (phase == CyclePrediction.Phase.FERTILE || phase == CyclePrediction.Phase.OVULATION) b.viewBackground.setBackgroundTintList(tint(ctx, R.color.bg_insight_positive));
            else if (phase == CyclePrediction.Phase.LUTEAL) b.viewBackground.setBackgroundTintList(tint(ctx, R.color.bg_streak_card));
        }

        if (flow) {
            int color = log.flowIntensity == 1 ? R.color.bg_day_period
                    : log.flowIntensity == 2 ? R.color.pink_500 : R.color.icon_ai_insight;
            b.viewBackground.setBackgroundTintList(tint(ctx, color));
            b.tvDayNumber.setTextColor(ContextCompat.getColor(ctx, R.color.text_on_primary));
        } else if (p != null && day.equals(p.ovulation)) {
            b.viewBackground.setBackgroundTintList(tint(ctx, R.color.accent_purple));
            b.tvDayNumber.setTextColor(ContextCompat.getColor(ctx, R.color.text_on_primary));
        } else if (p != null && p.fertile.contains(day)) {
            b.viewBackground.setBackgroundTintList(tint(ctx, R.color.bg_day_fertile));
            b.tvDayNumber.setTextColor(ContextCompat.getColor(ctx, R.color.text_day_fertile));
        } else if (predicted) {
            // Dashed outline, like the legend; a filled cell means a logged day.
            b.viewBackground.setBackgroundResource(R.drawable.bg_heatmap_predicted);
            b.viewBackground.setBackgroundTintList(null);
            b.tvDayNumber.setTextColor(ContextCompat.getColor(ctx, R.color.text_day_period));
        }

        if (log != null && log.symptoms != null && !log.symptoms.isEmpty() && !log.symptoms.equalsIgnoreCase("None")) {
            b.viewSymptomDot.setVisibility(View.VISIBLE);
        }
        if (selected.contains(day)) b.viewSelectionBorder.setVisibility(View.VISIBLE);
        if (day.equals(LocalDate.now())) b.viewTodayRing.setVisibility(View.VISIBLE);
    }

    private static ColorStateList tint(Context ctx, int color) {
        return ColorStateList.valueOf(ContextCompat.getColor(ctx, color));
    }

    @Override
    public int getItemCount() {
        return days.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final ItemCalendarDayBinding binding;

        Holder(ItemCalendarDayBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
