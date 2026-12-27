package com.vitalflow.app.ui.fitness;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.vitalflow.app.R;

/**
 * Three nested rings (Fitness tab): workouts against the goal (green), minutes (amber) and sets (blue).
 * Drawn, and they grow in once when the numbers first arrive; with animations off they're simply there.
 * The card around it carries the spoken summary.
 */
public class WeekRingsView extends View {

    private static final int[] HUES = {R.color.lumen_hue_green, R.color.lumen_hue_amber, R.color.lumen_hue_blue};
    private static final int[] WASHES = {R.color.lumen_wash_green, R.color.lumen_wash_amber, R.color.lumen_wash_blue};

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final float stroke;
    private final float gap;
    private final float[] shares = new float[3];
    private float grown = 1f;
    private boolean shown;
    @Nullable private ValueAnimator grow;

    public WeekRingsView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        stroke = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 9, getResources().getDisplayMetrics());
        gap = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 4, getResources().getDisplayMetrics());
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(stroke);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(stroke);
        arc.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Each 0–1. The first time, the rings grow in. */
    public void setShares(float workouts, float minutes, float sets) {
        shares[0] = clamp(workouts);
        shares[1] = clamp(minutes);
        shares[2] = clamp(sets);
        if (!shown) {
            shown = true;
            grow = ValueAnimator.ofFloat(0f, 1f);
            grow.setDuration(700);
            grow.setInterpolator(new DecelerateInterpolator());
            grow.addUpdateListener(a -> {
                grown = (float) a.getAnimatedValue();
                invalidate();
            });
            grow.start();
        } else {
            invalidate();
        }
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (grow != null) grow.cancel();
        grown = 1f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float size = Math.min(getWidth(), getHeight());
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float radius = size / 2f - stroke / 2f;
        for (int i = 0; i < 3; i++) {
            box.set(cx - radius, cy - radius, cx + radius, cy + radius);
            track.setColor(ContextCompat.getColor(getContext(), WASHES[i]));
            canvas.drawOval(box, track);
            float sweep = 360f * shares[i] * grown;
            if (sweep > 0) {
                arc.setColor(ContextCompat.getColor(getContext(), HUES[i]));
                canvas.drawArc(box, -90f, Math.max(sweep, 1f), false, arc);
            }
            radius -= stroke + gap;
        }
    }
}
