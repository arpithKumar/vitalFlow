package com.vitalflow.app.ui.lumen;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Bundle;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import com.vitalflow.app.R;

import java.util.List;

/**
 * Lumen trend chart (docs/design/lumen-v5-vitals-chart.html): a smooth line through the points
 * with a dot on each, an optional usual-range band, a light side scale, labels along the bottom,
 * and one selected point with a value bubble. With day ranges set, each point is a day: a soft bar
 * runs from that day's lowest to highest value and the line joins the daily averages. Points are
 * placed by time. Tapping selects the nearest point; screen readers can move point by point.
 */
public class AreaChartView extends View {

    /** Told when the person taps a point. */
    public interface OnPointSelected {
        void onSelected(int index);
    }

    /** A point's text: the bubble, and what screen readers say ("72 bpm · Thu 10, 9:41 AM"). */
    public interface Label {
        String of(int index);
    }

    /** A time's label along the bottom ("Thu", "3 Dec"). */
    public interface TimeLabel {
        String of(long time);
    }

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint point = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint range = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axisText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint drop = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bubble = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bubbleText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path curve = new Path();
    private final RectF rect = new RectF();
    private final float dp;
    private final int touchSlop;
    private final Access access;
    @ColorInt private int hue;

    private long[] times = new long[0];
    private float[] values = new float[0];
    /** Each day's lowest and highest value; empty when the points are single readings. */
    private float[] lows = new float[0], highs = new float[0];
    private float bandLow = Float.NaN, bandHigh = Float.NaN;
    private int selected = -1;
    @Nullable private Label label;
    @Nullable private TimeLabel timeLabel;
    @Nullable private OnPointSelected listener;
    private float downX, downY;

    public AreaChartView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2.5f * dp);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        band.setColor(ColorUtils.setAlphaComponent(ContextCompat.getColor(context, R.color.lumen_hue_green), 33));
        int muted = ContextCompat.getColor(context, R.color.lumen_muted);
        grid.setStyle(Paint.Style.STROKE);
        grid.setStrokeWidth(dp);
        grid.setColor(ContextCompat.getColor(context, R.color.lumen_hairline));
        grid.setPathEffect(new DashPathEffect(new float[]{2 * dp, 3 * dp}, 0));
        axisText.setColor(muted);
        axisText.setTextSize(sp(11));
        drop.setStyle(Paint.Style.STROKE);
        drop.setStrokeWidth(1.2f * dp);
        drop.setColor(ColorUtils.setAlphaComponent(muted, 128));
        drop.setPathEffect(new DashPathEffect(new float[]{2 * dp, 3 * dp}, 0));
        int signal = ContextCompat.getColor(context, R.color.lumen_signal);
        halo.setColor(ColorUtils.setAlphaComponent(signal, 77));
        dot.setColor(signal);
        dotRing.setStyle(Paint.Style.STROKE);
        dotRing.setStrokeWidth(2 * dp);
        dotRing.setColor(ContextCompat.getColor(context, R.color.lumen_card));
        bubble.setColor(ContextCompat.getColor(context, R.color.lumen_ink));
        bubbleText.setColor(ContextCompat.getColor(context, R.color.lumen_card));
        bubbleText.setTextSize(sp(12));
        if (!isInEditMode()) {
            axisText.setTypeface(ResourcesCompat.getFont(context, R.font.manrope));
            bubbleText.setTypeface(ResourcesCompat.getFont(context, R.font.manrope));
        }
        setColor(ContextCompat.getColor(context, R.color.lumen_hue_rose));
        access = new Access();
        ViewCompat.setAccessibilityDelegate(this, access);
    }

    /** The line's colour (the reading type's hue); day bars are a soft version of it. */
    public void setColor(@ColorInt int hue) {
        this.hue = hue;
        line.setColor(hue);
        point.setColor(hue);
        invalidate();
    }

    /**
     * Points in time order. {@code lows}/{@code highs}, when not null, make each point a day with its
     * lowest and highest value. {@code low}/{@code high} is the usual range (NaN for none). The last
     * point is selected.
     */
    public void setData(long[] times, float[] values, float[] lows, float[] highs,
                        float low, float high, Label label, TimeLabel timeLabel) {
        this.times = times.clone();
        this.values = values.clone();
        boolean ranges = lows != null && highs != null && lows.length == values.length && highs.length == values.length;
        this.lows = ranges ? lows.clone() : new float[0];
        this.highs = ranges ? highs.clone() : new float[0];
        this.bandLow = low;
        this.bandHigh = high;
        this.label = label;
        this.timeLabel = timeLabel;
        this.selected = values.length - 1;
        access.invalidateRoot();
        invalidate();
    }

    public void setOnPointSelected(@Nullable OnPointSelected listener) {
        this.listener = listener;
    }

    /** Selects a point (e.g. the reading chosen in Recent logs or All readings). */
    public void select(int index) {
        if (index < 0 || index >= values.length) return;
        selected = index;
        access.invalidateRoot();
        invalidate();
    }

    // --- Scale ---

    private float lo, hi;
    private float[] ticks = new float[0];

    private float plotLeft() {
        float widest = 0;
        for (float t : ticks) widest = Math.max(widest, axisText.measureText(tickText(t)));
        return getPaddingLeft() + 16 * dp + widest + 8 * dp;
    }

    private float plotRight() {
        return getWidth() - getPaddingRight() - 16 * dp;
    }

    private float top() {
        return getPaddingTop() + 40 * dp; // room for the bubble
    }

    private float bottom() {
        return getHeight() - getPaddingBottom() - 24 * dp; // room for the labels below
    }

    private void scale() {
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (int i = 0; i < values.length; i++) {
            min = Math.min(min, days() ? lows[i] : values[i]);
            max = Math.max(max, days() ? highs[i] : values[i]);
        }
        if (!Float.isNaN(bandLow)) {
            min = Math.min(min, bandLow);
            max = Math.max(max, bandHigh);
        }
        float pad = Math.max((max - min) * 0.1f, 1f);
        lo = min - pad;
        hi = max + pad;
        ticks = ChartScale.ticks(lo, hi, 3);
    }

    private String tickText(float v) {
        return v == Math.rint(v) ? String.valueOf((int) v) : String.valueOf(v);
    }

    /** Whether each point is a day with its lowest and highest value. */
    private boolean days() {
        return lows.length > 0 && lows.length == values.length;
    }

    /** Points sit inside the plot with room for a day bar at each end. */
    private float inset() {
        return days() ? 10 * dp : 6 * dp;
    }

    private float x(long time) {
        float l = plotLeft() + inset(), r = plotRight() - inset();
        if (times.length < 2 || times[times.length - 1] == times[0]) return (l + r) / 2f;
        float f = (time - times[0]) / (float) (times[times.length - 1] - times[0]);
        return l + f * (r - l);
    }

    private float x(int i) {
        return x(times[i]);
    }

    private float y(float v) {
        return bottom() - (v - lo) / (hi - lo) * (bottom() - top());
    }

    // --- Drawing ---

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int n = values.length;
        if (n == 0) return;
        scale();
        float left = plotLeft(), right = plotRight();

        if (!Float.isNaN(bandLow)) {
            rect.set(left, y(bandHigh), right, y(bandLow));
            canvas.drawRoundRect(rect, 6 * dp, 6 * dp, band);
        }
        for (float t : ticks) {
            float ty = y(t);
            canvas.drawLine(left, ty, right, ty, grid);
            canvas.drawText(tickText(t), left - 8 * dp - axisText.measureText(tickText(t)),
                    ty - (axisText.ascent() + axisText.descent()) / 2f, axisText);
        }
        drawTimeLabels(canvas, left, right);

        // Each day's lowest to highest.
        if (days()) {
            float gap = n > 1 ? (x(n - 1) - x(0)) / (n - 1) : 20 * dp;
            float w = Math.max(3 * dp, Math.min(12 * dp, gap * 0.55f));
            for (int i = 0; i < n; i++) {
                range.setColor(ColorUtils.setAlphaComponent(hue, i == selected ? 97 : 46));
                float cx = x(i);
                float top = y(highs[i]), bottom = Math.max(y(lows[i]), top + w);
                rect.set(cx - w / 2f, top, cx + w / 2f, bottom);
                canvas.drawRoundRect(rect, w / 2f, w / 2f, range);
            }
        }

        if (n > 1) {
            curve.reset();
            curve.moveTo(x(0), y(values[0]));
            for (int i = 0; i < n - 1; i++) {
                // Catmull-Rom through the points, as cubic Béziers.
                float x0 = x(Math.max(i - 1, 0)), y0 = y(values[Math.max(i - 1, 0)]);
                float x1 = x(i), y1 = y(values[i]);
                float x2 = x(i + 1), y2 = y(values[i + 1]);
                float x3 = x(Math.min(i + 2, n - 1)), y3 = y(values[Math.min(i + 2, n - 1)]);
                curve.cubicTo(x1 + (x2 - x0) / 6f, y1 + (y2 - y0) / 6f, x2 - (x3 - x1) / 6f, y2 - (y3 - y1) / 6f, x2, y2);
            }
            canvas.drawPath(curve, line);
        }
        // A dot on each point while they are far enough apart to tell.
        if (n == 1 || (x(n - 1) - x(0)) / (n - 1) >= 7 * dp) {
            for (int i = 0; i < n; i++) canvas.drawCircle(x(i), y(values[i]), 2.8f * dp, point);
        }

        if (selected < 0 || selected >= n) return;
        float sx = x(selected), sy = y(values[selected]);
        if (!days()) canvas.drawLine(sx, sy + 6 * dp, sx, bottom(), drop);
        canvas.drawCircle(sx, sy, 9 * dp, halo);
        canvas.drawCircle(sx, sy, 5 * dp, dot);
        canvas.drawCircle(sx, sy, 5 * dp, dotRing);
        if (label != null) {
            String text = label.of(selected);
            float w = bubbleText.measureText(text) + 18 * dp;
            float h = 24 * dp;
            float above = days() ? y(highs[selected]) : sy;
            float bx = Math.max(getPaddingLeft() + 2 * dp, Math.min(sx - w / 2f, getWidth() - getPaddingRight() - w - 2 * dp));
            float by = Math.max(getPaddingTop(), above - h - 10 * dp);
            rect.set(bx, by, bx + w, by + h);
            canvas.drawRoundRect(rect, 12 * dp, 12 * dp, bubble);
            Paint.FontMetrics fm = bubbleText.getFontMetrics();
            canvas.drawText(text, bx + 9 * dp, by + h / 2f - (fm.ascent + fm.descent) / 2f, bubbleText);
        }
    }

    /** Up to seven evenly spaced labels along the bottom (days for a week, dates for longer). */
    private void drawTimeLabels(Canvas canvas, float left, float right) {
        if (timeLabel == null || times.length == 0) return;
        long first = times[0], last = times[times.length - 1];
        // Up to about a week: one label under each day (at its midday). Longer: evenly spaced.
        java.util.List<Long> at = new java.util.ArrayList<>();
        if (last - first <= 8 * 86_400_000L) {
            java.time.ZoneId zone = java.time.ZoneId.systemDefault();
            java.time.LocalDate d = java.time.Instant.ofEpochMilli(first).atZone(zone).toLocalDate();
            java.time.LocalDate end = java.time.Instant.ofEpochMilli(last).atZone(zone).toLocalDate();
            for (; !d.isAfter(end); d = d.plusDays(1)) {
                long noon = d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli();
                at.add(Math.max(first, Math.min(last, noon)));
            }
        } else {
            for (int k = 0; k < 5; k++) at.add(first + (last - first) * k / 4);
        }
        float baseline = getHeight() - getPaddingBottom() - 6 * dp;
        float lastEnd = -Float.MAX_VALUE;
        for (long t : at) {
            String text = timeLabel.of(t);
            float w = axisText.measureText(text);
            float cx = Math.max(left + w / 2f, Math.min(x(t), right - w / 2f));
            if (cx - w / 2f < lastEnd + 6 * dp) continue; // would overlap the previous label
            canvas.drawText(text, cx - w / 2f, baseline, axisText);
            lastEnd = cx + w / 2f;
        }
    }

    // --- Touch: tap selects the nearest point ---

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (values.length == 0) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                return true;
            case MotionEvent.ACTION_UP:
                if (Math.abs(e.getX() - downX) < touchSlop && Math.abs(e.getY() - downY) < touchSlop) {
                    choose(nearest(e.getX()));
                    performClick();
                }
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    private void choose(int index) {
        select(index);
        if (listener != null) listener.onSelected(index);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private int nearest(float px) {
        scale();
        int best = 0;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < values.length; i++) {
            float d = Math.abs(x(i) - px);
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return best;
    }

    // --- Screen readers: each point (or day) is its own item ---

    @Override
    protected boolean dispatchHoverEvent(MotionEvent event) {
        return access.dispatchHoverEvent(event) || super.dispatchHoverEvent(event);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        return access.dispatchKeyEvent(event) || super.dispatchKeyEvent(event);
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, @Nullable Rect previouslyFocused) {
        super.onFocusChanged(gainFocus, direction, previouslyFocused);
        access.onFocusChanged(gainFocus, direction, previouslyFocused);
    }

    private final class Access extends ExploreByTouchHelper {
        Access() {
            super(AreaChartView.this);
        }

        @Override
        protected int getVirtualViewAt(float px, float py) {
            return values.length == 0 ? HOST_ID : nearest(px);
        }

        @Override
        protected void getVisibleVirtualViews(List<Integer> ids) {
            for (int i = 0; i < values.length; i++) ids.add(i);
        }

        // ExploreByTouchHelper still requires bounds in the parent for each virtual item.
        @SuppressWarnings("deprecation")
        @Override
        protected void onPopulateNodeForVirtualView(int id, @NonNull AccessibilityNodeInfoCompat node) {
            if (id >= values.length || getWidth() == 0) {
                node.setContentDescription("");
                node.setBoundsInParent(new Rect(0, 0, 1, 1));
                return;
            }
            scale();
            node.setContentDescription(label != null ? label.of(id) : String.valueOf(values[id]));
            node.setSelected(id == selected);
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK);
            float half = values.length > 1 ? Math.max(8 * dp, (x(1) - x(0)) / 2f) : 24 * dp;
            int cx = Math.round(x(id));
            node.setBoundsInParent(new Rect(Math.max(0, cx - Math.round(half)), Math.round(top()),
                    Math.min(getWidth(), cx + Math.round(half)), Math.round(bottom())));
        }

        @Override
        protected boolean onPerformActionForVirtualView(int id, int action, @Nullable Bundle arguments) {
            if (action != AccessibilityNodeInfoCompat.ACTION_CLICK || id >= values.length) return false;
            choose(id);
            invalidateVirtualView(id);
            sendEventForVirtualView(id, android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED);
            return true;
        }
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}
