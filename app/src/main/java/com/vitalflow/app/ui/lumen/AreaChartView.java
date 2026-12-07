package com.vitalflow.app.ui.lumen;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.ColorUtils;

import com.vitalflow.app.R;

/**
 * Lumen area chart (plan §9.5): a frameless smooth curve with a soft fill, an optional
 * normal-range band, and one selected point with a dashed drop line and a value bubble. Points are
 * placed by time. Tapping the chart selects the nearest point.
 */
public class AreaChartView extends View {

    /** Told when the person taps a point. */
    public interface OnPointSelected {
        void onSelected(int index);
    }

    /** The bubble text for a point ("72 · Thu"). */
    public interface Label {
        String of(int index);
    }

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bandText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint drop = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bubble = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bubbleText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path curve = new Path();
    private final Path area = new Path();
    private final RectF rect = new RectF();
    private final float dp;
    private final int touchSlop;

    private long[] times = new long[0];
    private float[] values = new float[0];
    private float bandLow = Float.NaN, bandHigh = Float.NaN;
    @Nullable private String bandLabel;
    private int selected = -1;
    @Nullable private Label label;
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
        int green = ContextCompat.getColor(context, R.color.lumen_hue_green);
        band.setColor(ColorUtils.setAlphaComponent(green, 33));
        bandText.setColor(green);
        bandText.setTextSize(sp(12));
        drop.setStyle(Paint.Style.STROKE);
        drop.setStrokeWidth(1.2f * dp);
        drop.setColor(ColorUtils.setAlphaComponent(ContextCompat.getColor(context, R.color.lumen_muted), 128));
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
            bandText.setTypeface(ResourcesCompat.getFont(context, R.font.manrope));
            bubbleText.setTypeface(ResourcesCompat.getFont(context, R.font.manrope));
        }
        setColor(ContextCompat.getColor(context, R.color.lumen_hue_rose));
    }

    /** The curve's colour (the reading type's hue); the fill is a soft version of it. */
    public void setColor(@ColorInt int hue) {
        line.setColor(hue);
        fill.setColor(ColorUtils.setAlphaComponent(hue, 41));
        invalidate();
    }

    /**
     * Points in time order. {@code low}/{@code high} is the normal range (NaN for none), with its
     * caption. The last point is selected.
     */
    public void setData(long[] times, float[] values, float low, float high, @Nullable String bandCaption, Label label) {
        this.times = times.clone();
        this.values = values.clone();
        this.bandLow = low;
        this.bandHigh = high;
        this.bandLabel = bandCaption;
        this.label = label;
        this.selected = values.length - 1;
        invalidate();
    }

    public void setOnPointSelected(@Nullable OnPointSelected listener) {
        this.listener = listener;
    }

    /** Selects a point (e.g. the reading tapped in Recent logs). */
    public void select(int index) {
        if (index < 0 || index >= values.length) return;
        selected = index;
        invalidate();
    }

    // --- Scale ---

    private float left() {
        return getPaddingLeft() + 16 * dp;
    }

    private float right() {
        return getWidth() - getPaddingRight() - 16 * dp;
    }

    private float top() {
        return getPaddingTop() + 40 * dp; // room for the bubble
    }

    private float bottom() {
        return getHeight() - getPaddingBottom() - 8 * dp;
    }

    private float lo, hi;

    private void scale() {
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (float v : values) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        if (!Float.isNaN(bandLow)) {
            min = Math.min(min, bandLow);
            max = Math.max(max, bandHigh);
        }
        float pad = Math.max((max - min) * 0.12f, 1f);
        lo = min - pad;
        hi = max + pad;
    }

    private float x(int i) {
        if (times.length < 2 || times[times.length - 1] == times[0]) return (left() + right()) / 2f;
        float f = (times[i] - times[0]) / (float) (times[times.length - 1] - times[0]);
        return left() + f * (right() - left());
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
        float full = getHeight() - getPaddingBottom();

        if (!Float.isNaN(bandLow)) {
            rect.set(getPaddingLeft(), y(bandHigh), getWidth() - getPaddingRight(), y(bandLow));
            canvas.drawRoundRect(rect, 10 * dp, 10 * dp, band);
            if (bandLabel != null) canvas.drawText(bandLabel, 16 * dp, rect.top - bandText.ascent() + 4 * dp, bandText);
        }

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
        if (n > 1) {
            area.set(curve);
            area.lineTo(x(n - 1), full);
            area.lineTo(x(0), full);
            area.close();
            canvas.drawPath(area, fill);
            canvas.drawPath(curve, line);
        }

        if (selected < 0 || selected >= n) return;
        float sx = x(selected), sy = y(values[selected]);
        canvas.drawLine(sx, sy + 6 * dp, sx, full, drop);
        canvas.drawCircle(sx, sy, 9 * dp, halo);
        canvas.drawCircle(sx, sy, 5 * dp, dot);
        canvas.drawCircle(sx, sy, 5 * dp, dotRing);
        if (label != null) {
            String text = label.of(selected);
            float w = bubbleText.measureText(text) + 18 * dp;
            float h = 24 * dp;
            float bx = Math.max(getPaddingLeft() + 2 * dp, Math.min(sx - w / 2f, getWidth() - getPaddingRight() - w - 2 * dp));
            float by = Math.max(getPaddingTop(), sy - h - 12 * dp);
            rect.set(bx, by, bx + w, by + h);
            canvas.drawRoundRect(rect, 12 * dp, 12 * dp, bubble);
            Paint.FontMetrics fm = bubbleText.getFontMetrics();
            canvas.drawText(text, bx + 9 * dp, by + h / 2f - (fm.ascent + fm.descent) / 2f, bubbleText);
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
                    int nearest = nearest(e.getX());
                    select(nearest);
                    performClick();
                    if (listener != null) listener.onSelected(nearest);
                }
                return true;
            default:
                return super.onTouchEvent(e);
        }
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

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}
