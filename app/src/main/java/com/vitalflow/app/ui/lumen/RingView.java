package com.vitalflow.app.ui.lumen;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.widget.FrameLayout;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.vitalflow.app.R;

/**
 * Lumen ring (plan §9.5): a soft tinted disc inside a thin progress ring, holding an icon or a
 * number. The track is the ring colour at low strength; the arc starts at the top.
 */
public class RingView extends FrameLayout {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final float strokeWidth;
    private float progress;

    public RingView(@NonNull Context context) {
        this(context, null);
    }

    public RingView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
        float density = getResources().getDisplayMetrics().density;
        int ringColor;
        int fillColor;
        float width;
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.RingView);
        try {
            ringColor = a.getColor(R.styleable.RingView_ringColor, 0xFF888888);
            fillColor = a.getColor(R.styleable.RingView_ringFill, 0);
            width = a.getDimension(R.styleable.RingView_ringWidth, 3 * density);
            progress = clamp(a.getFloat(R.styleable.RingView_ringProgress, 0f));
        } finally {
            a.recycle();
        }
        strokeWidth = width;
        for (Paint p : new Paint[]{track, arc}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(strokeWidth);
        }
        arc.setStrokeCap(Paint.Cap.ROUND);
        fill.setStyle(Paint.Style.FILL);
        setColors(ringColor, fillColor);
    }

    /** The ring's colour and the disc's tint (0 for no disc). */
    public void setColors(@ColorInt int ringColor, @ColorInt int fillColor) {
        arc.setColor(ringColor);
        track.setColor(ColorUtils.setAlphaComponent(ringColor, 64));
        fill.setColor(fillColor);
        invalidate();
    }

    /** How much of the ring is drawn, 0 to 1. */
    public void setProgress(float fraction) {
        progress = clamp(fraction);
        invalidate();
    }

    public float getProgress() {
        return progress;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = size / 2f - strokeWidth;
        if (fill.getColor() != 0) canvas.drawCircle(cx, cy, r - strokeWidth * 1.2f, fill);
        bounds.set(cx - r, cy - r, cx + r, cy + r);
        canvas.drawOval(bounds, track);
        if (progress > 0f) canvas.drawArc(bounds, -90f, 360f * progress, false, arc);
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }
}
