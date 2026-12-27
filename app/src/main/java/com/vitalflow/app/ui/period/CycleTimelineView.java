package com.vitalflow.app.ui.period;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Bundle;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import com.vitalflow.app.R;
import com.vitalflow.app.ui.lumen.Reveal;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Cycle history as a timeline (docs/design/lumen-v5-steps-sleep-cycle.html, option A): one row per
 * cycle, newest on top. A bar's length is the cycle's length on one shared scale, its dark start the
 * days of bleeding; a dashed line marks the average. The cycle going on now is striped up to today.
 * Cycles clearly off the person's usual range have their length in amber. Rows can be tapped, and
 * screen readers step through them.
 */
public class CycleTimelineView extends View {

    /** One row: start date as written, length (or today's day for the cycle going on), days of bleeding. */
    record Row(String date, int days, int periodDays, String end, boolean current, boolean differs) {
    }

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint period = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stripe = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint today = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint average = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint date = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint length = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selection = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float dp;
    private final int ink, muted, amber;
    private final Access access;

    private final List<Row> rows = new ArrayList<>();
    private float averageDays = Float.NaN;
    private int selected = -1;
    @Nullable private IntConsumer onSelected;
    @Nullable private List<String> spoken;

    public CycleTimelineView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        ink = ContextCompat.getColor(context, R.color.lumen_ink);
        muted = ContextCompat.getColor(context, R.color.lumen_muted);
        amber = ContextCompat.getColor(context, R.color.lumen_hue_amber);
        track.setColor(ContextCompat.getColor(context, R.color.lumen_wash_magenta));
        period.setColor(ContextCompat.getColor(context, R.color.lumen_hue_magenta));
        stripe.setColor(ContextCompat.getColor(context, R.color.lumen_wash_magenta));
        stripe.setStrokeWidth(4 * dp);
        today.setColor(ink);
        average.setStyle(Paint.Style.STROKE);
        average.setStrokeWidth(1.5f * dp);
        average.setColor(muted);
        average.setPathEffect(new DashPathEffect(new float[]{3 * dp, 3 * dp}, 0));
        date.setColor(muted);
        date.setTextSize(sp(12.5f));
        length.setColor(ink);
        length.setTextSize(sp(13));
        length.setTextAlign(Paint.Align.RIGHT);
        length.setFakeBoldText(true);
        selection.setColor(ContextCompat.getColor(context, R.color.lumen_paper_alt));
        if (!isInEditMode()) {
            date.setTypeface(ResourcesCompat.getFont(context, R.font.manrope));
            length.setTypeface(ResourcesCompat.getFont(context, R.font.manrope));
        }
        access = new Access();
        ViewCompat.setAccessibilityDelegate(this, access);
        setFocusable(true);
    }

    private final Reveal reveal = new Reveal(this);

    /** The bars grow out from the left (when the chart is switched to). */
    void playIn() {
        reveal.play();
    }

    @Override
    protected void onDetachedFromWindow() {
        reveal.end();
        super.onDetachedFromWindow();
    }

    void setData(List<Row> rows, float averageDays, List<String> spoken) {
        this.rows.clear();
        this.rows.addAll(rows);
        this.averageDays = averageDays;
        this.spoken = List.copyOf(spoken);
        this.selected = -1;
        requestLayout();
        access.invalidateRoot();
        invalidate();
    }

    void setOnRowSelected(@Nullable IntConsumer listener) {
        onSelected = listener;
    }

    private float rowHeight() {
        // Grows with the text size, never below a 40 dp touch row.
        Paint.FontMetrics fm = date.getFontMetrics();
        return Math.max(40 * dp, (fm.descent - fm.ascent) * 2.2f);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int height = Math.round(rows.size() * rowHeight()) + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), resolveSize(height, heightSpec));
    }

    private float dateWidth() {
        float w = 0;
        for (Row r : rows) w = Math.max(w, date.measureText(r.date()));
        return Math.min(w, getWidth() * 0.34f) + 12 * dp;
    }

    private float endWidth() {
        float w = 0;
        for (Row r : rows) w = Math.max(w, length.measureText(r.end()));
        return w + 12 * dp;
    }

    private float scaleDays() {
        float max = Float.isNaN(averageDays) ? 0 : averageDays;
        for (Row r : rows) max = Math.max(max, r.days());
        return Math.max(1, max);
    }

    private float trackLeft() {
        return getPaddingLeft() + dateWidth();
    }

    private float trackWidth() {
        return getWidth() - getPaddingRight() - endWidth() - trackLeft();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (rows.isEmpty()) return;
        float rh = rowHeight(), barH = Math.min(18 * dp, rh * 0.45f), r = barH / 2;
        float left = trackLeft(), width = trackWidth() * reveal.value(), scale = scaleDays();
        float right = getWidth() - getPaddingRight();
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            float top = getPaddingTop() + i * rh, cy = top + rh / 2;
            if (i == selected) {
                rect.set(getPaddingLeft() - 6 * dp, top + 2 * dp, right + 6 * dp, top + rh - 2 * dp);
                canvas.drawRoundRect(rect, 12 * dp, 12 * dp, selection);
            }
            canvas.drawText(row.date(), getPaddingLeft(), cy - (date.ascent() + date.descent()) / 2, date);
            float barEnd = left + width * row.days() / scale;
            if (row.current()) {
                // The days so far, striped; today is the dark mark.
                for (float x = left + r; x < barEnd; x += 8 * dp) {
                    canvas.drawLine(x, cy - r + dp, x, cy + r - dp, stripe);
                }
            } else {
                rect.set(left, cy - r, Math.max(left + barH, barEnd), cy + r);
                canvas.drawRoundRect(rect, r, r, track);
            }
            float periodEnd = left + width * Math.min(row.periodDays(), row.days()) / scale;
            rect.set(left, cy - r, Math.max(left + barH, periodEnd), cy + r);
            canvas.drawRoundRect(rect, r, r, period);
            if (row.current()) {
                rect.set(barEnd - 1.5f * dp, cy - r - 2 * dp, barEnd + 1.5f * dp, cy + r + 2 * dp);
                canvas.drawRoundRect(rect, dp, dp, today);
            }
            length.setColor(row.current() ? muted : row.differs() ? amber : ink);
            canvas.drawText(row.end(), right, cy - (length.ascent() + length.descent()) / 2, length);
        }
        if (!Float.isNaN(averageDays)) {
            float ax = left + trackWidth() * averageDays / scale;
            canvas.drawLine(ax, getPaddingTop() + 4 * dp, ax, getPaddingTop() + rows.size() * rh - 4 * dp, average);
        }
    }

    private int rowAt(float y) {
        int i = (int) ((y - getPaddingTop()) / rowHeight());
        return i >= 0 && i < rows.size() ? i : -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (rows.isEmpty()) return false;
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() == MotionEvent.ACTION_UP) {
            int i = rowAt(e.getY());
            if (i >= 0) select(i);
            performClick();
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    void select(int index) {
        if (index < 0 || index >= rows.size()) return;
        selected = index;
        invalidate();
        if (onSelected != null) onSelected.accept(index);
    }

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
            super(CycleTimelineView.this);
        }

        @Override
        protected int getVirtualViewAt(float px, float py) {
            int i = rowAt(py);
            return i < 0 ? HOST_ID : i;
        }

        @Override
        protected void getVisibleVirtualViews(List<Integer> ids) {
            for (int i = 0; i < rows.size(); i++) ids.add(i);
        }

        // ExploreByTouchHelper still requires bounds in the parent for each virtual item.
        @SuppressWarnings("deprecation")
        @Override
        protected void onPopulateNodeForVirtualView(int id, @NonNull AccessibilityNodeInfoCompat node) {
            if (id >= rows.size()) {
                node.setContentDescription("");
                node.setBoundsInParent(new Rect(0, 0, 1, 1));
                return;
            }
            node.setContentDescription(spoken != null && id < spoken.size() ? spoken.get(id) : rows.get(id).date());
            node.setSelected(id == selected);
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK);
            float rh = rowHeight();
            int top = Math.round(getPaddingTop() + id * rh);
            node.setBoundsInParent(new Rect(0, top, Math.max(1, getWidth()), Math.round(top + rh)));
        }

        @Override
        protected boolean onPerformActionForVirtualView(int id, int action, @Nullable Bundle arguments) {
            if (action != AccessibilityNodeInfoCompat.ACTION_CLICK || id >= rows.size()) return false;
            select(id);
            invalidateVirtualView(id);
            sendEventForVirtualView(id, android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED);
            return true;
        }
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}
