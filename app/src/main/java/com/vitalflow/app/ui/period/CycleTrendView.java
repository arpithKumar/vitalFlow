package com.vitalflow.app.ui.period;

import android.content.Context;
import android.graphics.Canvas;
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
 * Cycle history as a trend (docs/design/lumen-v5-steps-sleep-cycle.html, option B): one dot per
 * finished cycle, oldest on the left, its length written above it and joined to the next; the
 * person's usual range as a soft magenta band behind. Cycles clearly off that range are amber.
 * Tapping a dot selects it; screen readers step through the dots.
 */
public class CycleTrendView extends View {

    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bandLabel = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint value = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float dp;
    private final int hue, outside;
    private final Access access;

    private final List<CycleLengths.Bar> bars = new ArrayList<>();
    private final List<Boolean> differs = new ArrayList<>();
    private String[] dates = new String[0];
    private List<String> spoken = List.of();
    private int usualLow, usualHigh;
    @Nullable private String usualText;
    private int selected = -1;
    @Nullable private IntConsumer onSelected;

    public CycleTrendView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        hue = ContextCompat.getColor(context, R.color.lumen_hue_magenta);
        outside = ContextCompat.getColor(context, R.color.lumen_hue_amber);
        band.setColor(ContextCompat.getColor(context, R.color.lumen_wash_magenta));
        bandLabel.setColor(hue);
        bandLabel.setTextSize(sp(10.5f));
        bandLabel.setTextAlign(Paint.Align.RIGHT);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2 * dp);
        line.setColor(hue);
        value.setColor(ContextCompat.getColor(context, R.color.lumen_ink));
        value.setTextSize(sp(13));
        value.setTextAlign(Paint.Align.CENTER);
        value.setFakeBoldText(true);
        halo.set(value);
        halo.setStyle(Paint.Style.STROKE);
        halo.setStrokeWidth(4 * dp);
        halo.setStrokeJoin(Paint.Join.ROUND);
        halo.setColor(paper(context));
        label.setColor(ContextCompat.getColor(context, R.color.lumen_muted));
        label.setTextSize(sp(11));
        label.setTextAlign(Paint.Align.CENTER);
        if (!isInEditMode()) {
            value.setTypeface(ResourcesCompat.getFont(context, R.font.manrope));
            halo.setTypeface(value.getTypeface());
            label.setTypeface(ResourcesCompat.getFont(context, R.font.manrope));
            bandLabel.setTypeface(label.getTypeface());
        }
        access = new Access();
        ViewCompat.setAccessibilityDelegate(this, access);
        setFocusable(true);
    }

    /** The page colour (true black in the OLED theme). */
    private static int paper(Context context) {
        TypedValue tv = new TypedValue();
        if (context.getTheme().resolveAttribute(R.attr.vfPaper, tv, true)) {
            return tv.resourceId != 0 ? ContextCompat.getColor(context, tv.resourceId) : tv.data;
        }
        return ContextCompat.getColor(context, R.color.lumen_paper);
    }

    private float sp(float size) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, getResources().getDisplayMetrics());
    }

    /** Finished cycles (oldest first) with their start dates, which differ, the usual range and what screen readers say per dot. */
    private final Reveal reveal = new Reveal(this);

    /** The dots rise out of the usual range (when the chart is switched to). */
    void playIn() {
        reveal.play();
    }

    @Override
    protected void onDetachedFromWindow() {
        reveal.end();
        super.onDetachedFromWindow();
    }

    /** A cycle\'s height while revealing: from the middle of the usual range to its own length. */
    private float dotY(int days) {
        float mid = (usualLow + usualHigh) / 2f;
        return y(mid + (days - mid) * reveal.value());
    }

    void setData(List<CycleLengths.Bar> bars, String[] dates, List<Boolean> differs, int usualLow, int usualHigh,
                 @Nullable String usualText, List<String> spoken) {
        this.bars.clear();
        this.bars.addAll(bars);
        this.differs.clear();
        this.differs.addAll(differs);
        this.dates = dates.clone();
        this.usualLow = usualLow;
        this.usualHigh = usualHigh;
        this.usualText = usualText;
        this.spoken = List.copyOf(spoken);
        this.selected = -1;
        access.invalidateRoot();
        invalidate();
    }

    void setOnDotSelected(@Nullable IntConsumer listener) {
        onSelected = listener;
    }

    // --- Scale: a few days either side of the lengths ---

    private float low() {
        float min = usualLow;
        for (CycleLengths.Bar b : bars) min = Math.min(min, b.lengthDays());
        return min - 4;
    }

    private float high() {
        float max = usualHigh;
        for (CycleLengths.Bar b : bars) max = Math.max(max, b.lengthDays());
        return max + 4;
    }

    private float labelsHeight() {
        Paint.FontMetrics fm = label.getFontMetrics();
        return (fm.descent - fm.ascent) + 8 * dp;
    }

    private float top() {
        Paint.FontMetrics fm = value.getFontMetrics();
        return getPaddingTop() + (fm.descent - fm.ascent) + 10 * dp;
    }

    private float bottom() {
        return getHeight() - getPaddingBottom() - labelsHeight();
    }

    private float y(float days) {
        return bottom() - (days - low()) / (high() - low()) * (bottom() - top());
    }

    private float slot() {
        return (getWidth() - getPaddingLeft() - getPaddingRight()) / (float) Math.max(1, bars.size());
    }

    private float x(int i) {
        return getPaddingLeft() + slot() * (i + 0.5f);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (bars.isEmpty()) return;
        float left = getPaddingLeft(), right = getWidth() - getPaddingRight();

        // The usual range (at least a thin band when every cycle was the same length).
        float bandTop = y(usualHigh + 0.5f), bandBottom = y(usualLow - 0.5f);
        rect.set(left, bandTop, right, bandBottom);
        canvas.drawRoundRect(rect, 8 * dp, 8 * dp, band);
        // Just under the band, so it never sits on a dot inside it.
        if (usualText != null) canvas.drawText(usualText, right - 6 * dp, bandBottom + 4 * dp - bandLabel.ascent(), bandLabel);

        for (int i = 1; i < bars.size(); i++) {
            canvas.drawLine(x(i - 1), dotY(bars.get(i - 1).lengthDays()), x(i), dotY(bars.get(i).lengthDays()), line);
        }
        float labelY = bottom() + 6 * dp - label.ascent();
        for (int i = 0; i < bars.size(); i++) {
            CycleLengths.Bar b = bars.get(i);
            float cx = x(i), cy = dotY(b.lengthDays());
            boolean off = i < differs.size() && differs.get(i);
            dot.setColor(off ? outside : hue);
            canvas.drawCircle(cx, cy, (i == selected ? 7.5f : 6) * dp, dot);
            String days = String.valueOf(b.lengthDays());
            canvas.drawText(days, cx, cy - 11 * dp, halo);
            canvas.drawText(days, cx, cy - 11 * dp, value);
            if (i < dates.length) canvas.drawText(dates[i], cx, labelY, label);
        }
    }

    private int indexAt(float px) {
        int i = (int) ((px - getPaddingLeft()) / slot());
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

    void select(int index) {
        if (index < 0 || index >= bars.size()) return;
        selected = index;
        invalidate();
        if (onSelected != null) onSelected.accept(index);
    }

    // --- Screen readers: each dot is its own item ---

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
            super(CycleTrendView.this);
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
            node.setContentDescription(id < spoken.size() ? spoken.get(id) : String.valueOf(bars.get(id).lengthDays()));
            node.setSelected(id == selected);
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK);
            int l = Math.round(getPaddingLeft() + slot() * id);
            node.setBoundsInParent(new Rect(Math.max(0, l), 0, Math.min(getWidth(), Math.round(l + slot())), getHeight()));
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
}
