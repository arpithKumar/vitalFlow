package com.vitalflow.app.ui.lumen;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.vitalflow.app.R;

/**
 * A ring that breathes outwards (the AI orb's halo). It is drawn, not moved: animating a view's
 * size or transparency makes Android send an accessibility update each frame, which kept the
 * screen from ever going idle for TalkBack and other accessibility services. Runs only while
 * shown, and stays still with animations off.
 */
public class PulseRingView extends View {

    private static final long PERIOD_MS = 2400;
    private static final float FROM = 0.92f, TO = 1.12f, START_ALPHA = 0.9f;

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    @Nullable private ValueAnimator pulse;
    private float t;
    private boolean running;

    public PulseRingView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1.5f,
                getResources().getDisplayMetrics()));
        ring.setColor(ContextCompat.getColor(context, R.color.lumen_signal));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Starts breathing (when the screen is visible); {@link #stop()} ends it. */
    public void start() {
        running = true;
        update();
    }

    public void stop() {
        running = false;
        update();
    }

    @Override
    public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        update();
    }

    @Override
    protected void onDetachedFromWindow() {
        cancel();
        super.onDetachedFromWindow();
    }

    private void update() {
        boolean wanted = running && isAttachedToWindow() && isShown() && ValueAnimator.areAnimatorsEnabled();
        if (!wanted) {
            cancel();
            return;
        }
        if (pulse != null) return;
        pulse = ValueAnimator.ofFloat(0f, 1f);
        pulse.setDuration(PERIOD_MS);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.setInterpolator(new LinearInterpolator());
        pulse.addUpdateListener(a -> {
            t = (float) a.getAnimatedValue();
            invalidate();
        });
        pulse.start();
    }

    private void cancel() {
        if (pulse != null) pulse.cancel();
        pulse = null;
        t = 1f; // nothing shows when still
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        float alpha = START_ALPHA * (1f - t);
        if (alpha <= 0f) return;
        float scale = FROM + (TO - FROM) * t;
        float half = ring.getStrokeWidth() / 2f;
        float r = (Math.min(getWidth(), getHeight()) / 2f - half) * scale;
        ring.setAlpha(Math.round(255 * alpha));
        canvas.drawCircle(getWidth() / 2f, getHeight() / 2f, r, ring);
    }
}
