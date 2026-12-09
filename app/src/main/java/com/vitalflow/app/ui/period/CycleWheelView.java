package com.vitalflow.app.ui.period;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.AccelerateDecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.vitalflow.app.R;

/**
 * The cycle as a ring of dots, one per day, starting at the top and going clockwise: period, fertile
 * window, ovulation and luteal days in their colours (follicular days plain). Today is a larger dot with a soft pulse, still
 * when the system's "remove animations" is on and paused while off screen (or scrolled out of view). The text in the middle
 * is laid over it by the layout.
 */
public class CycleWheelView extends View {

    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final int period, fertile, signal, luteal, other;

    private CyclePrediction.Phase[] days = new CyclePrediction.Phase[0];
    /** Today's day (0-based), or -1 when today isn't on the wheel. */
    private int today = -1;
    private float pulse;
    @Nullable private ValueAnimator pulser;

    public CycleWheelView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        period = ContextCompat.getColor(context, R.color.lumen_hue_magenta);
        fertile = ContextCompat.getColor(context, R.color.lumen_hue_green);
        signal = ContextCompat.getColor(context, R.color.lumen_signal);
        luteal = ColorUtils.setAlphaComponent(ContextCompat.getColor(context, R.color.lumen_hue_violet), 115);
        other = ContextCompat.getColor(context, R.color.lumen_hairline);
        int card = ContextCompat.getColor(context, R.color.lumen_card);
        disc.setColor(card);
        ring.setStyle(Paint.Style.STROKE);
        ring.setColor(card);
        ring.setStrokeWidth(2 * dp);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** The days of the cycle by phase ({@link CyclePrediction#wheel()}) and which one is today (-1 for none). */
    void setDays(CyclePrediction.Phase[] days, int today) {
        this.days = days.clone();
        this.today = today >= 0 && today < days.length ? today : -1;
        updatePulse();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int size = Math.round(200 * dp);
        int w = resolveSize(size, widthSpec);
        int h = resolveSize(size, heightSpec);
        int side = Math.min(w, h);
        setMeasuredDimension(side, side);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float outer = Math.min(cx, cy) - 11 * dp;
        canvas.drawCircle(cx, cy, outer * 0.77f, disc);
        int n = days.length;
        if (n == 0) return;
        // Smaller dots on long cycles, so they never touch.
        float r = Math.min(5 * dp, (float) (Math.PI * outer / n) * 0.62f);
        for (int i = 0; i < n; i++) {
            double angle = Math.toRadians(-90 + i * 360.0 / n);
            float x = cx + (float) (outer * Math.cos(angle));
            float y = cy + (float) (outer * Math.sin(angle));
            if (i == today) {
                int color = colorOf(days[i]) == other ? signal : colorOf(days[i]);
                dot.setColor(ColorUtils.setAlphaComponent(color, Math.round(80 * (1 - pulse))));
                canvas.drawCircle(x, y, 9 * dp + 4 * dp * pulse, dot);
                dot.setColor(color);
                canvas.drawCircle(x, y, 8 * dp, dot);
                canvas.drawCircle(x, y, 8 * dp, ring);
            } else {
                dot.setColor(colorOf(days[i]));
                canvas.drawCircle(x, y, r, dot);
            }
        }
    }

    private int colorOf(@Nullable CyclePrediction.Phase phase) {
        if (phase == null) return other;
        return switch (phase) {
            case MENSTRUAL -> period;
            case FERTILE -> fertile;
            case OVULATION -> signal;
            case LUTEAL -> luteal;
            default -> other;
        };
    }

    // --- Today's pulse ---

    /** Scrolling the wheel out of view pauses the pulse; scrolling back resumes it. */
    private final ViewTreeObserver.OnScrollChangedListener onScroll = this::updatePulse;
    private final Rect visible = new Rect();

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnScrollChangedListener(onScroll);
        updatePulse();
    }

    @Override
    protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnScrollChangedListener(onScroll);
        stopPulse();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updatePulse();
    }

    private void updatePulse() {
        boolean wanted = today >= 0 && isAttachedToWindow() && isShown() && ValueAnimator.areAnimatorsEnabled()
                && getLocalVisibleRect(visible);
        if (!wanted) {
            stopPulse();
            return;
        }
        if (pulser != null) return;
        pulser = ValueAnimator.ofFloat(0f, 1f);
        pulser.setDuration(1600);
        pulser.setRepeatCount(ValueAnimator.INFINITE);
        pulser.setRepeatMode(ValueAnimator.REVERSE);
        pulser.setInterpolator(new AccelerateDecelerateInterpolator());
        pulser.addUpdateListener(a -> {
            pulse = (float) a.getAnimatedValue();
            invalidate();
        });
        pulser.start();
    }

    private void stopPulse() {
        if (pulser != null) pulser.cancel();
        pulser = null;
        pulse = 0;
    }
}
