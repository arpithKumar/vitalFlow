package com.vitalflow.app.ui.period;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.databinding.ItemCalendarDayBinding;
import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * The month grid: 6 weeks starting on Sunday. Logged period days and the (estimated) fertile window
 * are bands joined along each week; ovulation and today get a ring, a predicted period a dashed ring,
 * symptoms a dot.
 */
final class CycleCalendarAdapter extends RecyclerView.Adapter<CycleCalendarAdapter.Holder> {

    private enum Band { NONE, PERIOD, FERTILE }

    private YearMonth month = YearMonth.now();
    private final List<LocalDate> days = new ArrayList<>();
    @Nullable private CyclePrediction prediction;
    private Set<LocalDate> selected = Collections.emptySet();
    /** A screen reader clicked a day of this month (touch goes through the calendar's gestures). */
    @Nullable private BiConsumer<View, LocalDate> onDayClick;

    CycleCalendarAdapter() {
        showMonth(month);
    }

    void setOnDayClick(@Nullable BiConsumer<View, LocalDate> listener) {
        onDayClick = listener;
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

    /**
     * Days of this month between two cells (either order), up to today: days of other months and
     * days still to come can't be logged.
     */
    Set<LocalDate> range(int from, int to) {
        Set<LocalDate> range = new HashSet<>();
        LocalDate today = LocalDate.now();
        for (int i = Math.min(from, to); i <= Math.max(from, to) && i < days.size(); i++) {
            LocalDate day = days.get(i);
            if (YearMonth.from(day).equals(month) && !day.isAfter(today)) range.add(day);
        }
        return range;
    }

    /** Ring and band size at the normal text size, and the most a column has room for. */
    private static final float RING_DP = 32f, MAX_RING_DP = 46f;

    /**
     * Larger text (Android's font size): the ring and band grow with it up to what a column holds,
     * and past that the number shrinks just enough to stay inside its ring.
     */
    private static void fitToTextSize(ItemCalendarDayBinding b) {
        android.content.res.Resources r = b.getRoot().getResources();
        float scale = r.getConfiguration().fontScale;
        if (scale <= 1f) return;
        float dp = r.getDisplayMetrics().density;
        int ring = Math.round(Math.min(RING_DP * scale, MAX_RING_DP) * dp);
        b.viewRing.getLayoutParams().width = ring;
        b.viewRing.getLayoutParams().height = ring;
        b.viewBand.getLayoutParams().height = ring;
        b.getRoot().getLayoutParams().height = ring + Math.round(10 * dp);
        // The number fits a square a little inside the ring (its stroke and some air).
        int box = ring - Math.round(6 * dp);
        b.tvDayNumber.getLayoutParams().width = box;
        b.tvDayNumber.getLayoutParams().height = box;
        b.tvDayNumber.setGravity(android.view.Gravity.CENTER);
        b.tvDayNumber.setMaxLines(1);
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(b.tvDayNumber,
                Math.round(10 * dp), Math.round(b.tvDayNumber.getTextSize()), 1,
                android.util.TypedValue.COMPLEX_UNIT_PX);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        Holder holder = new Holder(ItemCalendarDayBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        fitToTextSize(holder.binding);
        // Clickable for screen readers only: a click listener would take the touches that the
        // calendar's tap, hold and drag gestures need.
        ViewCompat.setAccessibilityDelegate(holder.binding.getRoot(), new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClickable(true);
                info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK);
            }

            @Override
            public boolean performAccessibilityAction(@NonNull View host, int action, @Nullable Bundle args) {
                LocalDate clicked = dayAt(holder.getBindingAdapterPosition());
                if (action == AccessibilityNodeInfoCompat.ACTION_CLICK && onDayClick != null && clicked != null) {
                    onDayClick.accept(host, clicked);
                    return true;
                }
                return super.performAccessibilityAction(host, action, args);
            }
        });
        return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        ItemCalendarDayBinding b = holder.binding;
        Context ctx = b.getRoot().getContext();
        LocalDate day = days.get(position);
        b.tvDayNumber.setText(String.valueOf(day.getDayOfMonth()));

        // Reset (cells are reused)
        b.viewBand.setVisibility(View.INVISIBLE);
        b.viewRing.setVisibility(View.INVISIBLE);
        b.viewSymptomDot.setVisibility(View.INVISIBLE);
        b.tvDayNumber.setTypeface(Typeface.DEFAULT);
        b.tvDayNumber.setTextColor(color(ctx, R.color.lumen_ink));

        if (!YearMonth.from(day).equals(month)) {
            b.tvDayNumber.setTextColor(color(ctx, R.color.lumen_outline));
            b.getRoot().setContentDescription(null);
            b.getRoot().setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            return;
        }
        b.getRoot().setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);

        CyclePrediction p = prediction;
        PeriodLog log = p != null ? p.logsByDate.get(DateKeys.day(day)) : null;
        boolean hasSymptoms = log != null && !PeriodEntry.symptomsOf(log.symptoms).isEmpty();
        boolean ovulation = p != null && day.equals(p.ovulation) && bandOf(day) == Band.FERTILE;
        boolean predicted = p != null && p.predicted.contains(day) && !(log != null && log.isFlow);
        boolean today = day.equals(LocalDate.now());

        Band band = bandOf(day);
        if (band != Band.NONE) {
            int col = position % 7;
            boolean joinPrev = col > 0 && bandOf(days.get(position - 1)) == band;
            boolean joinNext = col < 6 && bandOf(days.get(position + 1)) == band;
            b.viewBand.setBackground(new BandDrawable(
                    color(ctx, band == Band.PERIOD ? R.color.lumen_wash_magenta : R.color.lumen_wash_green), joinPrev, joinNext));
            b.viewBand.setVisibility(View.VISIBLE);
            b.tvDayNumber.setTextColor(color(ctx, band == Band.PERIOD ? R.color.lumen_hue_magenta : R.color.lumen_hue_green));
        }

        if (selected.contains(day)) {
            ring(b, R.drawable.bg_lumen_circle, color(ctx, R.color.lumen_action_wash));
            b.tvDayNumber.setTextColor(color(ctx, R.color.lumen_ink));
        } else if (ovulation) {
            ring(b, R.drawable.bg_day_ring, color(ctx, R.color.lumen_signal));
        } else if (today) {
            ring(b, R.drawable.bg_day_ring, color(ctx, R.color.lumen_ink));
        } else if (predicted) {
            b.viewRing.setBackgroundResource(R.drawable.bg_day_ring_dashed);
            b.viewRing.setBackgroundTintList(null);
            b.viewRing.setVisibility(View.VISIBLE);
            b.tvDayNumber.setTextColor(color(ctx, R.color.lumen_hue_violet));
        }
        if (today) b.tvDayNumber.setTypeface(Typeface.DEFAULT_BOLD);
        if (hasSymptoms) b.viewSymptomDot.setVisibility(View.VISIBLE);

        b.getRoot().setContentDescription(describe(ctx, day, band, ovulation, predicted, hasSymptoms));
    }

    /** Logged period days, then the estimated fertile window (which includes ovulation). */
    private Band bandOf(LocalDate day) {
        CyclePrediction p = prediction;
        if (p == null || !YearMonth.from(day).equals(month)) return Band.NONE;
        PeriodLog log = p.logsByDate.get(DateKeys.day(day));
        if (log != null && log.isFlow) return Band.PERIOD;
        if (p.fertile.contains(day) && p.showsPhase(day)) return Band.FERTILE;
        return Band.NONE;
    }

    /**
     * A day's piece of a band. A side joined to the next day runs to the cell's edge; a free side
     * ends in a half circle around the number, the size of the day rings, so a single day is a circle.
     */
    private static final class BandDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final boolean joinPrev, joinNext;

        BandDrawable(int color, boolean joinPrev, boolean joinNext) {
            paint.setColor(color);
            this.joinPrev = joinPrev;
            this.joinNext = joinNext;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect bounds = getBounds();
            float r = bounds.height() / 2f;
            float cx = bounds.exactCenterX();
            boolean rtl = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            boolean joinLeft = rtl ? joinNext : joinPrev, joinRight = rtl ? joinPrev : joinNext;
            float left = joinLeft ? bounds.left : cx - r;
            float right = joinRight ? bounds.right : cx + r;
            // Rounded where free; square where it meets the neighbour (drawn past the edge, then clipped).
            rect.set(joinLeft ? left - r : left, bounds.top, joinRight ? right + r : right, bounds.bottom);
            canvas.save();
            canvas.clipRect(left, bounds.top, right, bounds.bottom);
            canvas.drawRoundRect(rect, r, r, paint);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter filter) {
            paint.setColorFilter(filter);
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static void ring(ItemCalendarDayBinding b, int drawable, int tint) {
        b.viewRing.setBackgroundResource(drawable);
        b.viewRing.setBackgroundTintList(ColorStateList.valueOf(tint));
        b.viewRing.setVisibility(View.VISIBLE);
    }

    /** "Monday, November 24, Period, Symptoms" for screen readers. */
    private static String describe(Context ctx, LocalDate day, Band band, boolean ovulation, boolean predicted,
                                   boolean symptoms) {
        StringBuilder text = new StringBuilder(day.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())));
        if (band == Band.PERIOD) text.append(", ").append(ctx.getString(R.string.cycle_legend_period));
        if (ovulation) text.append(", ").append(ctx.getString(R.string.cycle_legend_ovulation));
        else if (band == Band.FERTILE) text.append(", ").append(ctx.getString(R.string.cycle_legend_fertile));
        if (predicted) text.append(", ").append(ctx.getString(R.string.cycle_legend_predicted));
        if (symptoms) text.append(", ").append(ctx.getString(R.string.cycle_legend_symptoms));
        return text.toString();
    }

    private static int color(Context ctx, int res) {
        return ContextCompat.getColor(ctx, res);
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
