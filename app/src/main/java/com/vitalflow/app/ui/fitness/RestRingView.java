package com.vitalflow.app.ui.fitness;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.vitalflow.app.R;

/**
 * The big rest countdown in the focus view: a green ring that empties as the rest runs out, the time
 * in the middle. In the last 3 seconds it turns coral and a ring pulses out once a second. Drawn
 * (never a looping view animation); it redraws only while counting and shown, and with animations
 * off it moves once a second with the clock. The page around it says the time for screen readers.
 */
public class RestRingView extends View {

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pulse = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint time = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final float stroke;

    private long endsAt;
    private long totalMs;
    private long pausedMs;
    private String timeText = "";
    private String labelText = "";

    public RestRingView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        stroke = dp(14);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(stroke);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(stroke);
        arc.setStrokeCap(Paint.Cap.ROUND);
        pulse.setStyle(Paint.Style.STROKE);
        pulse.setStrokeWidth(dp(3));
        time.setTextAlign(Paint.Align.CENTER);
        time.setTypeface(ResourcesCompat.getFont(context, R.font.fraunces));
        time.setColor(ContextCompat.getColor(context, R.color.lumen_ink));
        label.setTextAlign(Paint.Align.CENTER);
        label.setColor(ContextCompat.getColor(context, R.color.lumen_muted));
        label.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14, getResources().getDisplayMetrics()));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    /**
     * @param endsAt   when the rest ends (wall clock), 0 when paused
     * @param pausedMs time left while paused
     */
    public void setRest(long endsAt, long totalMs, long pausedMs, String timeText, String labelText) {
        this.endsAt = endsAt;
        this.totalMs = totalMs;
        this.pausedMs = pausedMs;
        this.timeText = timeText;
        this.labelText = labelText;
        invalidate();
    }

    private long leftMs(long now) {
        return pausedMs > 0 ? pausedMs : Math.max(0, endsAt - now);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Context c = getContext();
        long now = System.currentTimeMillis();
        long left = leftMs(now);
        boolean last = pausedMs == 0 && left > 0 && left <= 3000;
        float share = totalMs > 0 ? Math.min(1f, left / (float) totalMs) : 1f;

        float size = Math.min(getWidth(), getHeight());
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = size / 2f - stroke / 2f - dp(10);
        box.set(cx - r, cy - r, cx + r, cy + r);
        int hue = ContextCompat.getColor(c, last ? R.color.lumen_action : R.color.lumen_hue_green);
        track.setColor(ContextCompat.getColor(c, last ? R.color.lumen_action_wash : R.color.lumen_wash_green));
        canvas.drawOval(box, track);
        arc.setColor(hue);
        if (share > 0) canvas.drawArc(box, -90f, 360f * share, false, arc);

        boolean moving = ValueAnimator.areAnimatorsEnabled();
        if (last && moving) {
            // One pulse a second, from the ring outwards, fading.
            float t = (left % 1000) / 1000f;
            float grow = 1f - t;
            pulse.setColor(hue);
            pulse.setAlpha((int) (200 * t));
            float pr = r + stroke / 2f + dp(10) * grow;
            canvas.drawCircle(cx, cy, pr, pulse);
        }

        time.setTextSize(r * 0.52f);
        float base = cy + time.getTextSize() * 0.25f;
        canvas.drawText(timeText, cx, base, time);
        canvas.drawText(labelText, cx, base + label.getTextSize() * 1.6f, label);

        if (moving && pausedMs == 0 && left > 0 && isShown()) postInvalidateOnAnimation();
    }
}
