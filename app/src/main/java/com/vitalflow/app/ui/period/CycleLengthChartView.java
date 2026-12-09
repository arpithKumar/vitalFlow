package com.vitalflow.app.ui.period;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.ColorUtils;

import com.vitalflow.app.R;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Cycle length chart: one rounded bar per cycle (its length in days written above it, the date it
 * started under it), the usual 21–35 day range as a soft green band behind, and a dashed line at
 * the average. Bars outside the usual range are amber. Tapping a bar selects it. The screen shows
 * the key under the chart.
 */
public class CycleLengthChartView extends View {

    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint average = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint value = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float dp;
    private final int hue, wash, outside, outsideWash;

    private final List<CycleLengths.Bar> bars = new ArrayList<>();
    private String[] dates = new String[0];
    private float averageDays = Float.NaN;
    private int selected = -1;
    @Nullable private IntConsumer onSelected;

    public CycleLengthChartView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        hue = ContextCompat.getColor(context, R.color.lumen_hue_magenta);
        wash = ContextCompat.getColor(context, R.color.lumen_wash_magenta);
        outside = ContextCompat.getColor(context, R.color.lumen_hue_amber);
        outsideWash = ContextCompat.getColor(context, R.color.lumen_wash_amber);
        band.setColor(ColorUtils.setAlphaComponent(ContextCompat.getColor(context, R.color.lumen_hue_green), 28));
        average.setStyle(Paint.Style.STROKE);
        average.setStrokeWidth(1.5f * dp);
        average.setColor(ContextCompat.getColor(context, R.color.lumen_muted));
        average.setPathEffect(new DashPathEffect(new float[]{4 * dp, 4 * dp}, 0));
        value.setColor(ContextCompat.getColor(context, R.color.lumen_ink));
        value.setTextSize(sp(15));
        value.setTextAlign(Paint.Align.CENTER);
        halo.set(value);
        halo.setStyle(Paint.Style.STROKE);
        halo.setStrokeWidth(4 * dp);
        halo.setStrokeJoin(Paint.Join.ROUND);
        halo.setColor(paper(context));
        label.setColor(ContextCompat.getColor(context, R.color.lumen_muted));
        label.setTextSize(sp(11));
        label.setTextAlign(Paint.Align.CENTER);
        if (!isInEditMode()) {
            value.setTypeface(ResourcesCompat.getFont(context, R.font.fraunces));
            halo.setTypeface(value.getTypeface());
            label.setTypeface(ResourcesCompat.getFont(context, R.font.manrope));
        }
    }

    /** The page colour (true black in the OLED theme). */
    private static int paper(Context context) {
        TypedValue tv = new TypedValue();
        if (context.getTheme().resolveAttribute(R.attr.vfPaper, tv, true)) {
            return tv.resourceId != 0 ? ContextCompat.getColor(context, tv.resourceId) : tv.data;
        }
        return ContextCompat.getColor(context, R.color.lumen_paper);
    }

    private float sp(int size) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, getResources().getDisplayMetrics());
    }

    /** The bars (oldest first) with their start dates, and the average length (NaN for none). The newest is selected. */
    void setData(List<CycleLengths.Bar> bars, String[] dates, float averageDays) {
        this.bars.clear();
        this.bars.addAll(bars);
        this.dates = dates.clone();
        this.averageDays = averageDays;
        this.selected = bars.size() - 1;
        invalidate();
    }

    void setOnBarSelected(@Nullable IntConsumer listener) {
        onSelected = listener;
    }

    // --- Scale: days from 14 to at least 39, so the usual band fills most of the height ---

    private float low() {
        return 14;
    }

    private float high() {
        float max = CycleLengths.USUAL_MAX + 4;
        for (CycleLengths.Bar b : bars) max = Math.max(max, b.lengthDays() + 3);
        return max;
    }

    private float labelsHeight() {
        Paint.FontMetrics fm = label.getFontMetrics();
        return (fm.descent - fm.ascent) + 6 * dp;
    }

    private float top() {
        Paint.FontMetrics fm = value.getFontMetrics();
        return getPaddingTop() + (fm.descent - fm.ascent) + 4 * dp;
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

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (bars.isEmpty()) return;
        float left = getPaddingLeft(), right = getWidth() - getPaddingRight();

        // The usual range.
        float bandTop = y(CycleLengths.USUAL_MAX), bandBottom = y(CycleLengths.USUAL_MIN);
        rect.set(left, bandTop, right, bandBottom);
        canvas.drawRoundRect(rect, 10 * dp, 10 * dp, band);

        // The average, behind the bars.
        if (!Float.isNaN(averageDays)) {
            float ay = y(averageDays);
            canvas.drawLine(left, ay, right, ay, average);
        }

        float slot = slot();
        float width = Math.min(slot * 0.56f, 34 * dp);
        Paint.FontMetrics lfm = label.getFontMetrics();
        for (int i = 0; i < bars.size(); i++) {
            CycleLengths.Bar b = bars.get(i);
            float cx = left + slot * (i + 0.5f);
            boolean usual = CycleLengths.isUsual(b.lengthDays());
            boolean on = i == selected;
            bar.setColor(usual ? (on ? hue : wash) : (on ? outside : outsideWash));
            float barTop = y(b.lengthDays());
            rect.set(cx - width / 2, barTop, cx + width / 2, bottom());
            canvas.drawRoundRect(rect, width / 2, width / 2, bar);
            // A page-coloured edge keeps the number readable over the band and the average line.
            String days = String.valueOf(b.lengthDays());
            canvas.drawText(days, cx, barTop - 4 * dp, halo);
            canvas.drawText(days, cx, barTop - 4 * dp, value);
            float labelY = bottom() + 4 * dp - lfm.ascent;
            if (i < dates.length) canvas.drawText(dates[i], cx, labelY, label);
        }

    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (bars.isEmpty()) return false;
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() == MotionEvent.ACTION_UP) {
            int i = (int) ((e.getX() - getPaddingLeft()) / slot());
            if (i >= 0 && i < bars.size()) select(i);
            performClick();
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    /** Selects a bar (also used by screen readers stepping through cycles). */
    void select(int index) {
        if (index < 0 || index >= bars.size()) return;
        selected = index;
        invalidate();
        if (onSelected != null) onSelected.accept(index);
    }

    int selected() {
        return selected;
    }
}
