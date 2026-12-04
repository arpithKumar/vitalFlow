package com.vitalflow.app.ui.period;

import android.annotation.SuppressLint;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.databinding.FragmentPeriodBinding;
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
        binding.btnPrevMonth.setOnClickListener(v -> showMonth(adapter.month().minusMonths(1)));
        binding.btnNextMonth.setOnClickListener(v -> showMonth(adapter.month().plusMonths(1)));
        binding.btnJumpToday.setOnClickListener(v -> showMonth(YearMonth.now()));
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
        if (month.equals(YearMonth.now())) binding.btnJumpToday.hide();
        else binding.btnJumpToday.show();
        binding.tvMonthName.setText(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())));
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
    }

    private void openLogSheet(Set<LocalDate> days) {
        List<String> keys = new ArrayList<>();
        for (LocalDate d : days) keys.add(DateKeys.day(d));
        BottomSheetPeriodLog sheet = new BottomSheetPeriodLog();
        sheet.setDateKeys(keys);
        sheet.setListener(host::saveLogs);
        sheet.show(host.getParentFragmentManager(), "PeriodLogSheet");
    }

    // --- Day tooltip ---

    private void dismissTooltip() {
        if (tooltip != null) tooltip.dismiss();
        tooltip = null;
    }

    @SuppressLint("InflateParams")
    private void showTooltip(@Nullable View anchor, LocalDate day) {
        if (anchor == null || getContext() == null) return;
        View view = LayoutInflater.from(getContext()).inflate(R.layout.layout_calender_tooltip, null);
        TextView tvDate = view.findViewById(R.id.tvTooltipDate);
        TextView tvStatus = view.findViewById(R.id.tvTooltipStatus);
        TextView tvDetails = view.findViewById(R.id.tvTooltipDetails);
        View dot = view.findViewById(R.id.viewStatusDot);

        DayInfo info = describe(day);
        tvDate.setText(day.format(DateTimeFormatter.ofPattern("EEEE, MMM dd", Locale.getDefault())));
        tvStatus.setText(info.status());
        dot.setBackgroundTintList(ColorStateList.valueOf(info.color()));
        tvDetails.setText(info.details());
        tvDetails.setVisibility(info.details().isEmpty() ? View.GONE : View.VISIBLE);

        tooltip = new PopupWindow(view, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        tooltip.setElevation(20);
        tooltip.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT)); // so a tap outside closes it
        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int xOff = anchor.getWidth() / 2 - view.getMeasuredWidth() / 2;
        int yOff = -anchor.getHeight() - view.getMeasuredHeight() + 10;
        tooltip.showAsDropDown(anchor, xOff, yOff);
    }

    private record DayInfo(String status, int color, String details) {
    }

    /**
     * What a day shows: logged flow or symptoms first, then estimates. Estimates are labelled as
     * such and never state a chance of pregnancy: a calendar estimate can't say that, and it is
     * not a form of birth control.
     */
    private DayInfo describe(LocalDate day) {
        CyclePrediction p = prediction;
        PeriodLog log = p != null ? p.logsByDate.get(DateKeys.day(day)) : null;
        boolean hasSymptoms = log != null && log.symptoms != null && !log.symptoms.isEmpty()
                && !log.symptoms.equalsIgnoreCase("None");
        if (log != null && log.isFlow) {
            String[] intensity = {"Light", "Medium", "Heavy"};
            int level = Math.max(1, Math.min(3, log.flowIntensity));
            int color = level == 1 ? R.color.bg_day_period : level == 2 ? R.color.pink_500 : R.color.icon_ai_insight;
            return new DayInfo("Period (" + intensity[level - 1] + ")", color(color),
                    hasSymptoms ? "Symptoms: " + log.symptoms : "");
        }
        if (p != null && day.equals(p.ovulation)) {
            return new DayInfo("Ovulation (estimate)", color(R.color.accent_purple), ESTIMATE_NOTE);
        }
        if (p != null && p.fertile.contains(day)) {
            return new DayInfo("Fertile window (estimate)", color(R.color.bg_day_fertile), ESTIMATE_NOTE);
        }
        if (p != null && p.predicted.contains(day)) {
            return new DayInfo("Predicted period", color(R.color.bg_day_period), "Estimated from your past cycles.");
        }
        if (hasSymptoms) {
            return new DayInfo("Symptoms logged", color(R.color.warning_yellow), log.symptoms);
        }
        return new DayInfo("Nothing logged", color(R.color.text_tertiary), "");
    }

    private static final String ESTIMATE_NOTE = "Estimated from your past cycles. Not a form of birth control.";

    private int color(int res) {
        return ContextCompat.getColor(requireContext(), res);
    }
}
