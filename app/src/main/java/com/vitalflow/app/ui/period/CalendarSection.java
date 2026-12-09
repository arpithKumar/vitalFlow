package com.vitalflow.app.ui.period;

import android.annotation.SuppressLint;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.databinding.FragmentPeriodBinding;
import com.vitalflow.app.databinding.LayoutCalendarTooltipBinding;
import com.vitalflow.app.utils.DateKeys;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The month calendar. Tap a day for what is logged or estimated; press and hold, then drag, to
 * select days and log them in one go.
 */
final class CalendarSection extends CycleSection {

    private static final long LONG_PRESS_MS = 400;
    private static final float TAP_SLOP_PX = 20;

    private final CycleCalendarAdapter adapter = new CycleCalendarAdapter();
    private final Handler handler = new Handler(Looper.getMainLooper());
    @Nullable private CyclePrediction prediction;

    // Drag-to-select state
    private Set<LocalDate> selection = Collections.emptySet();
    private int dragStart = -1;
    private boolean selecting = false;
    private boolean movedTooFar = false;
    private float downX, downY;
    @Nullable private Runnable longPress;
    @Nullable private PopupWindow tooltip;

    CalendarSection(PeriodFragment host, FragmentPeriodBinding binding) {
        super(host, binding);
        binding.recyclerCalendar.setLayoutManager(new GridLayoutManager(getContext(), 7));
        binding.recyclerCalendar.setAdapter(adapter);
        adapter.setOnDayClick(this::showTooltip);
        binding.btnPrevMonth.setOnClickListener(v -> showMonth(adapter.month().minusMonths(1)));
        binding.btnNextMonth.setOnClickListener(v -> showMonth(adapter.month().plusMonths(1)));
        binding.btnJumpToday.setOnClickListener(v -> showMonth(YearMonth.now()));
        showWeekdays();
        setupTouch();
        showMonth(YearMonth.now());
    }

    @Override
    void show(CyclePrediction prediction) {
        this.prediction = prediction;
        adapter.showPrediction(prediction);
    }

    @Override
    void release() {
        // A pending long press is not tied to the view and would fire against a closed screen.
        handler.removeCallbacksAndMessages(null);
        if (tooltip != null) tooltip.dismiss();
        tooltip = null;
        super.release();
    }

    private void showMonth(YearMonth month) {
        if (binding == null) return;
        adapter.showMonth(month);
        binding.btnJumpToday.setVisibility(month.equals(YearMonth.now()) ? View.GONE : View.VISIBLE);
        binding.tvMonthName.setText(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())));
    }

    /** S M T W T F S (in the phone's language), over the calendar's columns. */
    private void showWeekdays() {
        binding.weekdayRow.removeAllViews();
        DayOfWeek day = DayOfWeek.SUNDAY;
        for (int i = 0; i < 7; i++, day = day.plus(1)) {
            TextView label = new TextView(requireContext());
            label.setText(day.getDisplayName(TextStyle.NARROW, Locale.getDefault()));
            label.setGravity(Gravity.CENTER);
            label.setTextSize(12);
            label.setTextColor(color(R.color.lumen_muted));
            binding.weekdayRow.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    // --- Tap, hold and drag ---

    @SuppressLint("ClickableViewAccessibility")
    private void setupTouch() {
        binding.recyclerCalendar.setOnTouchListener((v, event) -> {
            if (binding == null) return false;
            View child = binding.recyclerCalendar.findChildViewUnder(event.getX(), event.getY());
            int pos = child != null ? binding.recyclerCalendar.getChildAdapterPosition(child) : -1;
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    // Pull to refresh must not take over while days are being selected.
                    binding.swipeRefresh.setEnabled(false);
                    dismissTooltip();
                    selecting = false;
                    movedTooFar = false;
                    select(Collections.emptySet());
                    dragStart = pos;
                    downX = event.getRawX();
                    downY = event.getRawY();
                    final int startPos = pos;
                    longPress = () -> {
                        selecting = true;
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                        if (startPos != -1) {
                            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                            select(adapter.range(dragStart, startPos));
                        }
                    };
                    handler.postDelayed(longPress, LONG_PRESS_MS);
                    return true;

                case MotionEvent.ACTION_MOVE:
                    if (!movedTooFar && (Math.abs(event.getRawX() - downX) > TAP_SLOP_PX
                            || Math.abs(event.getRawY() - downY) > TAP_SLOP_PX)) {
                        movedTooFar = true;
                        if (longPress != null) handler.removeCallbacks(longPress);
                    }
                    if (!selecting) return false;
                    // Keep the drag when the finger crosses to the next row.
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    if (pos != -1 && dragStart != -1) {
                        Set<LocalDate> range = adapter.range(dragStart, pos);
                        if (!range.equals(selection)) {
                            select(range);
                            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        }
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                    if (longPress != null) handler.removeCallbacks(longPress);
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                    binding.swipeRefresh.setEnabled(true);
                    if (selecting) {
                        if (!selection.isEmpty()) openLogSheet(selection);
                        select(Collections.emptySet());
                        selecting = false;
                    } else if (!movedTooFar) {
                        LocalDate day = adapter.dayAt(pos);
                        if (day != null && YearMonth.from(day).equals(adapter.month())) showTooltip(child, day);
                    }
                    dragStart = -1;
                    break;

                case MotionEvent.ACTION_CANCEL:
                    if (longPress != null) handler.removeCallbacks(longPress);
                    binding.swipeRefresh.setEnabled(true);
                    select(Collections.emptySet());
                    selecting = false;
                    movedTooFar = true;
                    dragStart = -1;
                    break;

                default:
                    break;
            }
            return false;
        });
    }

    private void select(Set<LocalDate> days) {
        selection = new HashSet<>(days);
        adapter.showSelection(selection);
        // While dragging, the title counts the days; it goes back to the month afterwards.
        if (binding == null) return;
        if (selection.isEmpty()) {
            binding.tvMonthName.setText(adapter.month().format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())));
        } else {
            binding.tvMonthName.setText(requireContext().getResources()
                    .getQuantityString(R.plurals.cycle_days_selected, selection.size(), selection.size()));
        }
    }

    private void openLogSheet(Set<LocalDate> days) {
        List<String> keys = new ArrayList<>();
        for (LocalDate d : days) keys.add(DateKeys.day(d));
        host.openLogSheet(keys, keys.size() == 1 ? existing(keys.get(0)) : null);
    }

    @Nullable
    private PeriodLog existing(String key) {
        return prediction != null ? prediction.logsByDate.get(key) : null;
    }

    // --- Day tooltip ---

    private void dismissTooltip() {
        if (tooltip != null) tooltip.dismiss();
        tooltip = null;
    }

    private void showTooltip(@Nullable View anchor, LocalDate day) {
        if (anchor == null || getContext() == null) return;
        LayoutCalendarTooltipBinding t = LayoutCalendarTooltipBinding.inflate(LayoutInflater.from(getContext()));
        DayInfo info = describe(day);
        String key = DateKeys.day(day);

        t.tvTooltipDate.setText(day.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())));
        if (info.pillBg() == 0) {
            // Nothing logged or estimated: plain text, no pill.
            t.tvTooltipStatus.setBackground(null);
            t.tvTooltipStatus.setPadding(0, 0, 0, 0);
            t.tvTooltipStatus.setTextSize(14);
            t.tvTooltipStatus.setTextColor(color(R.color.lumen_ink));
        } else {
            t.tvTooltipStatus.setBackgroundTintList(ColorStateList.valueOf(color(info.pillBg())));
            t.tvTooltipStatus.setTextColor(color(info.pillText()));
            t.tvTooltipStatus.setCompoundDrawablesRelative(dot(info.dot()), null, null, null);
        }
        t.tvTooltipStatus.setText(info.status());
        for (String symptom : info.symptoms()) t.groupTooltipSymptoms.addView(symptomChip(symptom));
        t.groupTooltipSymptoms.setVisibility(info.symptoms().isEmpty() ? View.GONE : View.VISIBLE);
        t.tvTooltipDetails.setText(info.details());
        t.tvTooltipDetails.setVisibility(info.details().isEmpty() ? View.GONE : View.VISIBLE);

        t.tvTooltipAction.setText(info.logged() ? R.string.cycle_day_edit : R.string.cycle_day_log);
        Drawable icon = ContextCompat.getDrawable(requireContext(), info.logged() ? R.drawable.ic_tb_pencil : R.drawable.ic_tb_plus);
        if (icon != null) {
            icon = icon.mutate();
            icon.setBounds(0, 0, dp(16), dp(16));
            icon.setTint(color(R.color.lumen_action));
        }
        t.tvTooltipAction.setCompoundDrawablesRelative(icon, null, null, null);
        // Days still to come can't be logged yet.
        t.tvTooltipAction.setVisibility(day.isAfter(LocalDate.now()) ? View.GONE : View.VISIBLE);
        t.tvTooltipAction.setOnClickListener(v -> {
            dismissTooltip();
            host.openLogSheet(Collections.singletonList(key), existing(key));
        });

        place(t, anchor);
    }

    /** Above the day with the arrow pointing down; below it (arrow up) when there is no room above. */
    private void place(LayoutCalendarTooltipBinding t, View anchor) {
        View view = t.getRoot();
        view.measure(View.MeasureSpec.makeMeasureSpec(dp(284), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int w = view.getMeasuredWidth();
        int h = view.getMeasuredHeight();
        int[] at = new int[2];
        anchor.getLocationOnScreen(at);
        Rect screen = new Rect();
        anchor.getWindowVisibleDisplayFrame(screen);
        int margin = dp(8);
        int centerX = at[0] + anchor.getWidth() / 2;
        int x = Math.max(screen.left + margin, Math.min(centerX - w / 2, screen.right - w - margin));
        boolean below = at[1] - h < screen.top + margin;
        t.arrowTop.setVisibility(below ? View.VISIBLE : View.GONE);
        t.arrowBottom.setVisibility(below ? View.GONE : View.VISIBLE);
        ImageView arrow = below ? t.arrowTop : t.arrowBottom;
        arrow.setTranslationX(centerX - x - view.getPaddingStart() - dp(8));
        // The root has 8dp padding around the card and arrow, so the arrow tip lands on the day's edge.
        int y = below ? at[1] + anchor.getHeight() - dp(2) : at[1] - h + dp(10);

        tooltip = new PopupWindow(view, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        tooltip.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT)); // so a tap outside closes it
        tooltip.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y);
    }

    private TextView symptomChip(String stored) {
        TextView chip = new TextView(requireContext());
        chip.setText(PeriodSymptom.label(requireContext(), stored));
        chip.setTextSize(12);
        chip.setTextColor(color(R.color.lumen_muted));
        chip.setBackgroundResource(R.drawable.bg_tooltip_symptom);
        chip.setPadding(dp(8), dp(2), dp(8), dp(2));
        return chip;
    }

    private Drawable dot(int colorRes) {
        Drawable dot = ContextCompat.getDrawable(requireContext(), R.drawable.shape_circle_solid);
        if (dot == null) return null;
        dot = dot.mutate();
        dot.setBounds(0, 0, dp(8), dp(8));
        dot.setTint(color(colorRes));
        return dot;
    }

    /**
     * What the tooltip says about a day. {@code pillBg} 0 means no pill (nothing logged or estimated).
     * {@code logged} is true when the day has an entry to edit.
     */
    private record DayInfo(String status, int pillBg, int pillText, int dot, String details,
                           List<String> symptoms, boolean logged) {
    }

    /**
     * Logged flow first, then estimates, then symptoms alone. Estimates are labelled as such and never
     * state a chance of pregnancy: a calendar estimate can't say that, and it is not birth control.
     */
    private DayInfo describe(LocalDate day) {
        CyclePrediction p = prediction;
        PeriodLog log = p != null ? p.logsByDate.get(DateKeys.day(day)) : null;
        List<String> symptoms = PeriodEntry.symptomsOf(log != null ? log.symptoms : null);
        boolean logged = log != null && (log.isFlow || !symptoms.isEmpty());
        if (log != null && log.isFlow) {
            int[] levels = {R.string.flow_light, R.string.flow_medium, R.string.flow_heavy};
            String level = requireContext().getString(levels[Math.max(1, Math.min(3, log.flowIntensity)) - 1]);
            return new DayInfo(requireContext().getString(R.string.cycle_day_period, level), R.color.lumen_wash_magenta,
                    R.color.lumen_hue_magenta, R.color.lumen_hue_magenta, "", symptoms, true);
        }
        if (p != null && day.equals(p.ovulation)) {
            return new DayInfo(requireContext().getString(R.string.cycle_day_ovulation), R.color.lumen_action_wash,
                    R.color.lumen_action, R.color.lumen_signal, requireContext().getString(R.string.cycle_day_estimate_note),
                    symptoms, logged);
        }
        if (p != null && p.fertile.contains(day)) {
            return new DayInfo(requireContext().getString(R.string.cycle_day_fertile), R.color.lumen_wash_green,
                    R.color.lumen_hue_green, R.color.lumen_hue_green, requireContext().getString(R.string.cycle_day_estimate_note),
                    symptoms, logged);
        }
        if (p != null && p.predicted.contains(day)) {
            return new DayInfo(requireContext().getString(R.string.cycle_day_predicted), R.color.lumen_wash_violet,
                    R.color.lumen_hue_violet, R.color.lumen_hue_violet, requireContext().getString(R.string.cycle_day_from_past),
                    symptoms, logged);
        }
        if (!symptoms.isEmpty()) {
            return new DayInfo(requireContext().getString(R.string.cycle_day_symptoms), R.color.lumen_wash_amber,
                    R.color.lumen_hue_amber, R.color.lumen_signal, "", symptoms, true);
        }
        return new DayInfo(requireContext().getString(R.string.cycle_day_nothing), 0, 0, 0, "", symptoms, false);
    }

    private int dp(int value) {
        return Math.round(value * requireContext().getResources().getDisplayMetrics().density);
    }

    private int color(int res) {
        return ContextCompat.getColor(requireContext(), res);
    }
}
