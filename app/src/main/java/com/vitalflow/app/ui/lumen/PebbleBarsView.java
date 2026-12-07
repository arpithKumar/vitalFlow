package com.vitalflow.app.ui.lumen;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.vitalflow.app.R;

/**
 * Lumen pebble bars (plan §9.5): one pill-shaped bar per day, scaled to the week's highest, with
 * the day's initial underneath. The highlighted day (today) is in full colour, the rest tinted.
 */
public class PebbleBarsView extends View {

    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int color;
    private final int tint;
    private final float gap;
    private final float minBar;
    private final float labelGap;
    private float[] values = new float[0];
    private String[] labels = new String[0];
    private int highlight = -1;

    public PebbleBarsView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.PebbleBarsView);
        try {
            color = a.getColor(R.styleable.PebbleBarsView_pebbleColor, 0xFF888888);
            tint = a.getColor(R.styleable.PebbleBarsView_pebbleTint, 0xFFDDDDDD);
        } finally {
            a.recycle();
        }
        float density = getResources().getDisplayMetrics().density;
        gap = 8 * density;
        minBar = 10 * density;
        labelGap = 6 * density;
        label.setColor(ContextCompat.getColor(context, R.color.lumen_muted));
        label.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12, getResources().getDisplayMetrics()));
        label.setTextAlign(Paint.Align.CENTER);
        if (!isInEditMode()) label.setTypeface(ResourcesCompat.getFont(context, R.font.manrope));
    }

    /** The bars (any unit; only their proportions show), their labels, and the day to highlight. */
    public void setData(float[] values, String[] labels, int highlight) {
        this.values = values.clone();
        this.labels = labels.clone();
        this.highlight = highlight;
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int n = values.length;
        if (n == 0) return;
        float max = 0;
        for (float v : values) max = Math.max(max, v);
        Paint.FontMetrics fm = label.getFontMetrics();
        float labelHeight = fm.descent - fm.ascent;
        float barsBottom = getHeight() - getPaddingBottom() - labelHeight - labelGap;
        float barsTop = getPaddingTop();
        float available = barsBottom - barsTop;
        float left = getPaddingLeft();
        float width = (getWidth() - getPaddingLeft() - getPaddingRight() - gap * (n - 1)) / n;
        float radius = Math.min(width / 2f, 12 * getResources().getDisplayMetrics().density);
        for (int i = 0; i < n; i++) {
            float h = max > 0 ? Math.max(minBar, values[i] / max * available) : minBar;
            float x = left + i * (width + gap);
            rect.set(x, barsBottom - h, x + width, barsBottom);
            bar.setColor(i == highlight ? color : tint);
            canvas.drawRoundRect(rect, radius, radius, bar);
            if (i < labels.length) {
                canvas.drawText(labels[i], x + width / 2f, barsBottom + labelGap - fm.ascent, label);
            }
        }
    }
}
