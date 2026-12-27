package com.vitalflow.app.ui.fitness;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.vitalflow.app.R;

/** One short bar per exercise at the top of the focus view: done green, the current one half, the rest pale. */
public class FocusSegmentsView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float[] fill = new float[0];

    public FocusSegmentsView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Each exercise's share done, 0–1. */
    public void setFill(float[] fill) {
        this.fill = fill;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int n = fill.length;
        if (n == 0) return;
        float gap = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 4, getResources().getDisplayMetrics());
        float w = (getWidth() - gap * (n - 1)) / n;
        float h = getHeight();
        float rad = h / 2f;
        int wash = ContextCompat.getColor(getContext(), R.color.lumen_wash_green);
        int hue = ContextCompat.getColor(getContext(), R.color.lumen_hue_green);
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < n; i++) {
            float left = rtl ? getWidth() - (i + 1) * w - i * gap : i * (w + gap);
            r.set(left, 0, left + w, h);
            paint.setColor(wash);
            canvas.drawRoundRect(r, rad, rad, paint);
            float f = Math.max(0f, Math.min(1f, fill[i]));
            if (f > 0) {
                if (rtl) r.set(left + w * (1 - f), 0, left + w, h);
                else r.set(left, 0, left + w * f, h);
                paint.setColor(hue);
                canvas.drawRoundRect(r, rad, rad, paint);
            }
        }
    }
}
