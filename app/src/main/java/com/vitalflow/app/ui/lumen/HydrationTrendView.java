package com.vitalflow.app.ui.lumen;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import com.vitalflow.app.R;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/**
 * Home's hydration trend (docs/design/lumen-v5-steps-sleep-cycle.html §4): the last 7 days, each
 * as a share of that day's own goal. {@link Style#DROPS}: one drop per day filled to its share, a
 * tick when full, today dashed while it is going. {@link Style#LINE}: a soft line through the days
 * with the goal as a dashed line. A tapped day is reported; each day is its own screen-reader item.
 */
public class HydrationTrendView extends View {

    public enum Style { DROPS, LINE }

    /** One day: its share of the goal (may pass 100), whether it was reached, whether it is today. */
    public record Day(int percent, boolean reached, boolean today, String label) {
    }

    private final float dp;
    private final int hue, wash, ink, muted;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dashed = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strong = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path area = new Path();
    @Nullable private Shader areaShader;
    private final Access access;
    private Style style = Style.DROPS;
    /** 0 = drops, 1 = line; between the two while switching. */
    private float morph;
    @Nullable private ValueAnimator morphAnimator;
    private List<Day> days = new ArrayList<>();
    private String goalText = "";
    private float[] xs = new float[0], ys = new float[0];
    private int selected = -1;
    @Nullable private IntConsumer onSelected;
    @Nullable private IntFunction<String> spoken;

    public HydrationTrendView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        hue = ContextCompat.getColor(context, R.color.lumen_hue_blue);
        wash = ContextCompat.getColor(context, R.color.lumen_wash_blue);
        ink = ContextCompat.getColor(context, R.color.lumen_ink);
        muted = ContextCompat.getColor(context, R.color.lumen_muted);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        dashed.setStyle(Paint.Style.STROKE);
        dashed.setStrokeWidth(1.5f * dp);
        dashed.setPathEffect(new DashPathEffect(new float[]{4 * dp, 4 * dp}, 0));
        tick.setStyle(Paint.Style.STROKE);
        tick.setStrokeWidth(2.4f * dp);
        tick.setStrokeCap(Paint.Cap.ROUND);
        tick.setStrokeJoin(Paint.Join.ROUND);
        Typeface manrope = isInEditMode() ? Typeface.DEFAULT : ResourcesCompat.getFont(context, R.font.manrope);
        text.setTypeface(manrope);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(sp(11.5f));
        strong.setTypeface(Typeface.create(manrope, Typeface.BOLD));
        strong.setTextAlign(Paint.Align.CENTER);
        strong.setTextSize(sp(12));
        access = new Access();
        ViewCompat.setAccessibilityDelegate(this, access);
        setFocusable(true);
    }

    /** Switches style: animated once the view is on screen (the drops fade as the line rises). */
    public void setStyle(Style style) {
        if (this.style == style) return;
        this.style = style;
        float target = style == Style.LINE ? 1f : 0f;
        if (morphAnimator != null) morphAnimator.cancel();
        if (!isLaidOut()) {
            morph = target;
            requestLayout();
        } else {
            morphAnimator = ValueAnimator.ofFloat(morph, target);
            morphAnimator.setDuration(Motion.STANDARD);
            morphAnimator.setInterpolator(Motion.STANDARD_EASE);
            morphAnimator.addUpdateListener(a -> {
                morph = (float) a.getAnimatedValue();
                requestLayout();
                invalidate();
            });
            morphAnimator.start();
        }
        invalidate();
        access.invalidateRoot();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (morphAnimator != null) morphAnimator.end();
        super.onDetachedFromWindow();
    }

    /** @param goalText the goal line's label in the line style ("goal") */
    public void setData(List<Day> days, String goalText) {
        this.days = new ArrayList<>(days);
        this.goalText = goalText;
        if (selected >= days.size()) selected = -1;
        invalidate();
        access.invalidateRoot();
    }

    public void setOnDaySelected(@Nullable IntConsumer listener) {
        onSelected = listener;
    }

    public void setSpoken(@Nullable IntFunction<String> spoken) {
        this.spoken = spoken;
    }

    // --- Measure: the labels grow with the font size ---

    private float labelsHeight() {
        // percentage + day name, each a line, with a little air
        return strong.getFontSpacing() + text.getFontSpacing() + 6 * dp;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int wanted = Math.round((56 + 56 * morph) * dp + labelsHeight() + getPaddingTop() + getPaddingBottom());
        setMeasuredDimension(width, resolveSize(wanted, heightSpec));
    }

    private float slot() {
        return days.isEmpty() ? 0 : (getWidth() - getPaddingLeft() - getPaddingRight()) / (float) days.size();
    }

    private float centerX(int i) {
        return getPaddingLeft() + slot() * (i + 0.5f);
    }

    private float chartBottom() {
        return getHeight() - getPaddingBottom() - labelsHeight();
    }

    // --- Draw ---

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (days.isEmpty()) return;
        if (morph < 1f) drawFaded(canvas, false, 1f - morph);
        if (morph > 0f) drawFaded(canvas, true, morph);
        drawLabels(canvas);
    }

    private void drawFaded(Canvas canvas, boolean line, float alpha) {
        boolean layer = alpha < 1f;
        if (layer) canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(alpha * 255));
        if (line) drawLine(canvas);
        else drawDrops(canvas);
        if (layer) canvas.restore();
    }

    private void drawLabels(Canvas canvas) {
        float y = chartBottom() + 4 * dp - strong.ascent();
        for (int i = 0; i < days.size(); i++) {
            Day d = days.get(i);
            float x = centerX(i);
            strong.setColor(ink);
            canvas.drawText(d.percent() + "%", x, y, strong);
            boolean strongLabel = d.today() || i == selected;
            Paint p = strongLabel ? strong : text;
            p.setColor(strongLabel ? ink : muted);
            canvas.drawText(d.label(), x, y + strong.descent() - text.ascent() + 2 * dp, p);
            p.setColor(ink);
            if (i == selected) {
                fill.setColor(ink);
                float under = y + strong.descent() + text.getFontSpacing() + 3 * dp;
                canvas.drawRoundRect(x - 8 * dp, under, x + 8 * dp, under + 2 * dp, dp, dp, fill);
            }
        }
    }

    /** A drop 34 × 52 units (as in the mockup), scaled to fit. */
    private void dropPath(Path p, float cx, float top, float s) {
        p.reset();
        p.moveTo(cx, top + 3 * s);
        p.cubicTo(cx + 7 * s, top + 13 * s, cx + 14 * s, top + 21 * s, cx + 14 * s, top + 31 * s);
        p.cubicTo(cx + 14 * s, top + 38.7f * s, cx + 7.7f * s, top + 45 * s, cx, top + 45 * s);
        p.cubicTo(cx - 7.7f * s, top + 45 * s, cx - 14 * s, top + 38.7f * s, cx - 14 * s, top + 31 * s);
        p.cubicTo(cx - 14 * s, top + 21 * s, cx - 7 * s, top + 13 * s, cx, top + 3 * s);
        p.close();
    }

    private void drawDrops(Canvas canvas) {
        float area = chartBottom() - getPaddingTop();
        float s = Math.min(area / 48f, slot() * 0.8f / 28f);
        float top = chartBottom() - 46 * s;
        for (int i = 0; i < days.size(); i++) {
            Day d = days.get(i);
            float cx = centerX(i);
            dropPath(path, cx, top, s);
            fill.setColor(wash);
            canvas.drawPath(path, fill);
            float share = Math.min(100, Math.max(0, d.percent())) / 100f;
            if (share > 0) {
                canvas.save();
                canvas.clipPath(path);
                float waterTop = top + 3 * s + 42 * s * (1 - share);
                fill.setColor(hue);
                canvas.drawRect(cx - 15 * s, waterTop, cx + 15 * s, top + 46 * s, fill);
                canvas.restore();
            }
            if (d.today() && !d.reached()) {
                dashed.setColor(hue);
                canvas.drawPath(path, dashed);
            }
            if (d.reached()) {
                tick.setColor(ContextCompat.getColor(getContext(), R.color.lumen_paper));
                path.reset();
                path.moveTo(cx - 6 * s, top + 32 * s);
                path.lineTo(cx - 2 * s, top + 36 * s);
                path.lineTo(cx + 6 * s, top + 28 * s);
                canvas.drawPath(path, tick);
            }
        }
    }

    private float lineTop() {
        return getPaddingTop() + text.getFontSpacing() + 4 * dp;
    }

    private float lineBottom() {
        return chartBottom() - 6 * dp;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        areaShader = new LinearGradient(0, lineTop(), 0, lineBottom(), ColorUtils.setAlphaComponent(hue, 72),
                ColorUtils.setAlphaComponent(hue, 0), Shader.TileMode.CLAMP);
    }

    private void drawLine(Canvas canvas) {
        float top = lineTop();
        float bottom = lineBottom();
        int most = 100;
        for (Day d : days) most = Math.max(most, d.percent());
        float scale = Math.max(120f, most * 1.1f);
        if (xs.length != days.size()) {
            xs = new float[days.size()];
            ys = new float[days.size()];
        }
        for (int i = 0; i < days.size(); i++) {
            xs[i] = centerX(i);
            // While switching in, the points rise from the bottom.
            ys[i] = bottom - (bottom - top) * Math.max(0, days.get(i).percent()) / scale * morph;
        }
        // Goal line at 100%, with its label at the end
        float gy = bottom - (bottom - top) * 100f / scale;
        dashed.setColor(ColorUtils.setAlphaComponent(ink, 140));
        canvas.drawLine(getPaddingLeft(), gy, getWidth() - getPaddingRight(), gy, dashed);
        text.setTextAlign(Paint.Align.RIGHT);
        text.setColor(muted);
        canvas.drawText(goalText, getWidth() - getPaddingRight(), gy - 5 * dp, text);
        text.setTextAlign(Paint.Align.CENTER);

        // A smooth line (horizontal tangents at each point keep it from overshooting)
        path.reset();
        path.moveTo(xs[0], ys[0]);
        for (int i = 1; i < xs.length; i++) {
            float mid = (xs[i - 1] + xs[i]) / 2;
            path.cubicTo(mid, ys[i - 1], mid, ys[i], xs[i], ys[i]);
        }
        area.set(path);
        area.lineTo(xs[xs.length - 1], bottom);
        area.lineTo(xs[0], bottom);
        area.close();
        fill.setShader(areaShader);
        canvas.drawPath(area, fill);
        fill.setShader(null);
        stroke.setColor(hue);
        stroke.setStrokeWidth(2.5f * dp);
        canvas.drawPath(path, stroke);

        for (int i = 0; i < xs.length; i++) {
            Day d = days.get(i);
            if (i == selected) {
                fill.setColor(ColorUtils.setAlphaComponent(hue, 50));
                canvas.drawCircle(xs[i], ys[i], 10 * dp, fill);
            }
            if (d.today() && !d.reached()) {
                fill.setColor(ContextCompat.getColor(getContext(), R.color.lumen_paper));
                canvas.drawCircle(xs[i], ys[i], 5 * dp, fill);
                stroke.setStrokeWidth(2 * dp);
                canvas.drawCircle(xs[i], ys[i], 5 * dp, stroke);
            } else {
                fill.setColor(hue);
                canvas.drawCircle(xs[i], ys[i], 4 * dp, fill);
            }
        }
    }

    // --- Touch ---

    private int indexAt(float x) {
        if (days.isEmpty()) return -1;
        int i = (int) ((x - getPaddingLeft()) / slot());
        return i >= 0 && i < days.size() ? i : -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (days.isEmpty()) return false;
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
        if (index < 0 || index >= days.size()) return;
        selected = index;
        invalidate();
        if (onSelected != null) onSelected.accept(index);
    }

    // --- Screen readers: each day is its own item ---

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
            super(HydrationTrendView.this);
        }

        @Override
        protected int getVirtualViewAt(float px, float py) {
            int i = indexAt(px);
            return i < 0 ? HOST_ID : i;
        }

        @Override
        protected void getVisibleVirtualViews(List<Integer> ids) {
            for (int i = 0; i < days.size(); i++) ids.add(i);
        }

        // ExploreByTouchHelper still requires bounds in the parent for each virtual item.
        @SuppressWarnings("deprecation")
        @Override
        protected void onPopulateNodeForVirtualView(int id, @NonNull AccessibilityNodeInfoCompat node) {
            if (id >= days.size() || getWidth() == 0) {
                node.setContentDescription("");
                node.setBoundsInParent(new Rect(0, 0, 1, 1));
                return;
            }
            node.setContentDescription(spoken != null ? spoken.apply(id) : days.get(id).percent() + "%");
            node.setSelected(id == selected);
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK);
            float slot = slot();
            int l = Math.round(getPaddingLeft() + slot * id);
            node.setBoundsInParent(new Rect(Math.max(0, l), 0, Math.min(getWidth(), Math.round(l + slot)), getHeight()));
        }

        @Override
        protected boolean onPerformActionForVirtualView(int id, int action, @Nullable Bundle arguments) {
            if (action != AccessibilityNodeInfoCompat.ACTION_CLICK || id >= days.size()) return false;
            select(id);
            invalidateVirtualView(id);
            sendEventForVirtualView(id, AccessibilityEvent.TYPE_VIEW_CLICKED);
            return true;
        }
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}
