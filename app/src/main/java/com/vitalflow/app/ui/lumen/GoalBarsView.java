package com.vitalflow.app.ui.lumen;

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

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import com.vitalflow.app.R;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/**
 * Bars against a goal (Steps and Sleep history, docs/design/lumen-v5-steps-sleep-cycle.html): one
 * rounded bar per slot, filled in the hue when it met the goal and in the wash when below, a dashed
 * goal line with its value at the side, and labels under some bars. A slot still going (today) is
 * outlined; a slot with nothing logged shows a short dash. Tapping a bar selects it; screen readers
 * step through the bars.
 */
public class GoalBarsView extends View {

    /** One bar: its value, whether anything was logged, whether it met the goal, and whether it is still going. */
    public record Bar(int value, boolean logged, boolean met, boolean ongoing) {
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint goalLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectedLabel = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint none = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float dp;
    private final Access access;

    private int hue, wash;
    private List<Bar> bars = List.of();
    /** New bars grow up from the baseline. */
    private final Reveal grow = new Reveal(this);
    private String[] labels = new String[0];
    private int goal;
    @Nullable private String goalText;
    private int selected = -1;
    @Nullable private IntConsumer onSelected;
    @Nullable private IntFunction<String> spoken;

    public GoalBarsView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        setColors(R.color.lumen_hue_green, R.color.lumen_wash_green);
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(1.5f * dp);
        outline.setPathEffect(new DashPathEffect(new float[]{3 * dp, 3 * dp}, 0));
        goalLine.setStyle(Paint.Style.STROKE);
        goalLine.setStrokeWidth(1.2f * dp);
        goalLine.setColor(ContextCompat.getColor(context, R.color.lumen_muted));
        goalLine.setPathEffect(new DashPathEffect(new float[]{4 * dp, 4 * dp}, 0));
        label.setColor(ContextCompat.getColor(context, R.color.lumen_muted));
        label.setTextSize(sp(11));
        label.setTextAlign(Paint.Align.CENTER);
        selectedLabel.set(label);
        selectedLabel.setColor(ContextCompat.getColor(context, R.color.lumen_ink));
        none.setColor(ContextCompat.getColor(context, R.color.lumen_outline));
        none.setStrokeWidth(2 * dp);
        none.setStrokeCap(Paint.Cap.ROUND);
        if (!isInEditMode()) {
            label.setTypeface(ResourcesCompat.getFont(context, R.font.manrope));
            selectedLabel.setTypeface(ResourcesCompat.getFont(context, R.font.manrope));
            selectedLabel.setFakeBoldText(true);
        }
        access = new Access();
        ViewCompat.setAccessibilityDelegate(this, access);
        setFocusable(true);
    }

    public void setColors(@ColorRes int hueRes, @ColorRes int washRes) {
        hue = ContextCompat.getColor(getContext(), hueRes);
        wash = ContextCompat.getColor(getContext(), washRes);
        outline.setColor(hue);
        invalidate();
    }

    /**
     * @param labels   one per bar; empty strings leave a bar unlabelled (a month shows a few dates)
     * @param goal     0 for no goal line (bars are then all in the hue)
     * @param goalText the goal as written beside its line ("9k"), or null
     * @param selected the bar selected at first, or -1
     */
    public void setData(List<Bar> bars, String[] labels, int goal, @Nullable String goalText, int selected) {
        boolean changed = !this.bars.equals(bars) || this.goal != goal;
        this.bars = List.copyOf(bars);
        if (changed) grow.play();
        this.labels = labels.clone();
        this.goal = goal;
        this.goalText = goalText;
        this.selected = selected;
        access.invalidateRoot();
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        grow.end();
        super.onDetachedFromWindow();
    }

    public void setOnBarSelected(@Nullable IntConsumer listener) {
        onSelected = listener;
    }

    /** What a screen reader says for each bar. */
    public void setSpoken(@Nullable IntFunction<String> spoken) {
        this.spoken = spoken;
    }

    // --- Layout ---

    private float labelsHeight() {
        Paint.FontMetrics fm = label.getFontMetrics();
        return (fm.descent - fm.ascent) + 8 * dp;
    }

    private float left() {
        return getPaddingLeft() + (goalText != null ? label.measureText(goalText) + 8 * dp : 0);
    }

    private float top() {
        return getPaddingTop() + 6 * dp;
    }

    private float bottom() {
        return getHeight() - getPaddingBottom() - labelsHeight();
    }

    private float slot() {
        return (getWidth() - getPaddingRight() - left()) / Math.max(1, bars.size());
    }

    private float high() {
        float max = goal * 1.25f;
        for (Bar b : bars) max = Math.max(max, b.value() * 1.08f);
        return Math.max(1, max);
    }

    private float y(float value) {
        return bottom() - value / high() * (bottom() - top());
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (bars.isEmpty()) return;
        float left = left(), right = getWidth() - getPaddingRight();
        if (goal > 0) {
            float gy = y(goal);
            canvas.drawLine(left, gy, right, gy, goalLine);
            if (goalText != null) {
                label.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(goalText, getPaddingLeft(), gy - (label.ascent() + label.descent()) / 2, label);
                label.setTextAlign(Paint.Align.CENTER);
            }
        }
        float slot = slot();
        float width = Math.max(2 * dp, Math.min(slot * 0.62f, 30 * dp));
        float radius = Math.min(width / 2, 8 * dp);
        float labelY = bottom() + 6 * dp - label.ascent();
        for (int i = 0; i < bars.size(); i++) {
            Bar b = bars.get(i);
            float cx = left + slot * (i + 0.5f);
            if (!b.logged()) {
                canvas.drawLine(cx - width / 4, bottom() - 3 * dp, cx + width / 4, bottom() - 3 * dp, none);
            } else {
                rect.set(cx - width / 2, Math.min(y(b.value() * grow.value()), bottom() - 2 * radius), cx + width / 2, bottom());
                fill.setColor(goal <= 0 || b.met() ? hue : wash);
                canvas.drawRoundRect(rect, radius, radius, fill);
                if (b.ongoing() && !b.met()) canvas.drawRoundRect(rect, radius, radius, outline);
            }
            if (i == selected && b.logged()) {
                rect.set(cx - width / 2 - 3 * dp, bottom() + 2 * dp, cx + width / 2 + 3 * dp, bottom() + 4 * dp);
                fill.setColor(hue);
                canvas.drawRoundRect(rect, dp, dp, fill);
            }
            if (i < labels.length && !labels[i].isEmpty()) {
                canvas.drawText(labels[i], cx, labelY, i == selected || b.ongoing() ? selectedLabel : label);
            }
        }
    }

    // --- Touch ---

    private int indexAt(float x) {
        int i = (int) ((x - left()) / slot());
        return i >= 0 && i < bars.size() ? i : -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (bars.isEmpty()) return false;
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() == MotionEvent.ACTION_UP) {
            int i = indexAt(e.getX());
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

    public void select(int index) {
        if (index < 0 || index >= bars.size()) return;
        selected = index;
        invalidate();
        if (onSelected != null) onSelected.accept(index);
    }

    // --- Screen readers: each bar is its own item ---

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
            super(GoalBarsView.this);
        }

        @Override
        protected int getVirtualViewAt(float px, float py) {
            int i = indexAt(px);
            return i < 0 ? HOST_ID : i;
        }

        @Override
        protected void getVisibleVirtualViews(List<Integer> ids) {
            for (int i = 0; i < bars.size(); i++) ids.add(i);
        }

        // ExploreByTouchHelper still requires bounds in the parent for each virtual item.
        @SuppressWarnings("deprecation")
        @Override
        protected void onPopulateNodeForVirtualView(int id, @NonNull AccessibilityNodeInfoCompat node) {
            if (id >= bars.size() || getWidth() == 0) {
                node.setContentDescription("");
                node.setBoundsInParent(new Rect(0, 0, 1, 1));
                return;
            }
            node.setContentDescription(spoken != null ? spoken.apply(id) : String.valueOf(bars.get(id).value()));
            node.setSelected(id == selected);
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK);
            float slot = slot();
            int l = Math.round(left() + slot * id);
            node.setBoundsInParent(new Rect(Math.max(0, l), Math.round(top()),
                    Math.min(getWidth(), Math.round(l + slot)), getHeight()));
        }

        @Override
        protected boolean onPerformActionForVirtualView(int id, int action, @Nullable Bundle arguments) {
            if (action != AccessibilityNodeInfoCompat.ACTION_CLICK || id >= bars.size()) return false;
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
