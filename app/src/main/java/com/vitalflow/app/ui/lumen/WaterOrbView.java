package com.vitalflow.app.ui.lumen;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.vitalflow.app.R;

/**
 * Lumen hydration orb (plan §9.5): a progress ring around a card-coloured disc that fills with a
 * wavy water level as the day's water reaches its goal. The amount is drawn by the layout on top.
 */
public class WaterOrbView extends View {

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint water = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final Path wave = new Path();
    private final RectF bounds = new RectF();
    private final float stroke;
    /** The level drawn (0 to 1), animated towards the real one. */
    private float level;
    @Nullable private ValueAnimator animator;

    public WaterOrbView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        stroke = 7 * getResources().getDisplayMetrics().density;
        int hue = ContextCompat.getColor(context, R.color.lumen_hue_blue);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(stroke);
        track.setColor(ContextCompat.getColor(context, R.color.lumen_hairline));
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(stroke);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(hue);
        disc.setColor(ContextCompat.getColor(context, R.color.lumen_card));
        water.setColor(ColorUtils.setAlphaComponent(hue, 97));
    }

    /** Today's water against the goal; animates from what is on screen when asked. */
    public void setLevel(float fraction, boolean animate) {
        float target = Math.max(0f, Math.min(1f, fraction));
        if (animator != null) animator.cancel();
        if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
            level = target;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(level, target);
        animator.setDuration(900);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            level = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = size / 2f - stroke;
        bounds.set(cx - r, cy - r, cx + r, cy + r);
        canvas.drawOval(bounds, track);
        if (level > 0f) canvas.drawArc(bounds, -90f, 360f * level, false, arc);

        float inner = r * 0.86f;
        canvas.drawCircle(cx, cy, inner, disc);
        if (level <= 0f) return;
        clip.reset();
        clip.addCircle(cx, cy, inner, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(clip);
        // A gentle wave across the water's surface, two crests wide.
        float surface = cy + inner - 2 * inner * level;
        float amp = inner * 0.06f;
        float left = cx - inner;
        float span = 2 * inner;
        wave.reset();
        wave.moveTo(left, surface);
        for (int i = 0; i < 4; i++) {
            float x0 = left + span * i / 4f;
            float x1 = left + span * (i + 1) / 4f;
            wave.quadTo((x0 + x1) / 2f, surface + (i % 2 == 0 ? -amp : amp), x1, surface);
        }
        wave.lineTo(cx + inner, cy + inner);
        wave.lineTo(left, cy + inner);
        wave.close();
        canvas.drawPath(wave, water);
        canvas.restoreToCount(save);
    }
}
