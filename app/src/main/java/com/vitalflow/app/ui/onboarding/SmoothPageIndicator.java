package com.vitalflow.app.ui.onboarding;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.viewpager2.widget.ViewPager2;

import com.vitalflow.app.R;

public class SmoothPageIndicator extends View {

    private int count = 3;
    private int currentPosition = 0;
    private float positionOffset = 0f;

    /** Each step is a dot; the current one stretches into a pill. Steps never overlap. */
    private final float dot = dp(7);
    private final float pill = dp(24);
    private final float gap = dp(7);

    private final Paint paintInactive = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintActive = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public SmoothPageIndicator(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        // Resolved from color tokens — respects light / dark mode
        paintInactive.setColor(ContextCompat.getColor(context, R.color.lumen_outline));
        paintActive.setColor(ContextCompat.getColor(context, R.color.lumen_ink));
    }

    public void attachToPager(ViewPager2 pager) {
        if (pager.getAdapter() != null) {
            this.count = pager.getAdapter().getItemCount();
        }
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageScrolled(int position, float positionOffset, int positionOffsetPixels) {
                SmoothPageIndicator.this.currentPosition = position;
                SmoothPageIndicator.this.positionOffset = positionOffset;
                invalidate();
            }
        });
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float totalWidth = (count - 1) * (dot + gap) + pill;
        setMeasuredDimension(resolveSize((int) Math.ceil(totalWidth) + getPaddingLeft() + getPaddingRight(), widthMeasureSpec),
                resolveSize((int) dot + getPaddingTop() + getPaddingBottom(), heightMeasureSpec));
    }

    /** How wide step i's place is right now: the current page's shrinks as the next one's grows. */
    private float share(int i) {
        if (i == currentPosition) return 1f - positionOffset;
        if (i == currentPosition + 1) return positionOffset;
        return 0f;
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    /** Ease in and out, so the stretch starts and settles softly. */
    private static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float top = (getHeight() - dot) / 2f;
        float radius = dot / 2f;

        float head = ease(clamp(positionOffset / 0.6f));
        float tail = ease(clamp((positionOffset - 0.4f) / 0.6f));

        // The steps' places for this moment of the swipe, drawn as plain dots. The two the ink is
        // moving between fade out under it, so no grey edge shows around the ink.
        float x = getPaddingLeft();
        float curLeft = 0, curRight = 0, nextLeft = 0, nextRight = 0;
        for (int i = 0; i < count; i++) {
            float width = dot + (pill - dot) * share(i);
            rect.set(x, top, x + width, top + dot);
            int alpha = i == currentPosition ? Math.round(255 * tail)
                    : i == currentPosition + 1 ? Math.round(255 * (1f - head)) : 255;
            paintInactive.setAlpha(alpha);
            canvas.drawRoundRect(rect, radius, radius, paintInactive);
            if (i == currentPosition) {
                curLeft = x;
                curRight = x + width;
            } else if (i == currentPosition + 1) {
                nextLeft = x;
                nextRight = x + width;
            }
            x += width + gap;
        }
        if (currentPosition >= count - 1 || positionOffset == 0f) {
            nextLeft = curLeft;
            nextRight = curRight;
        }

        // The ink is pulled like cheese: its front reaches the next step first, its back lets go later,
        // and it thins in the middle while stretched.
        float left = curLeft + (nextLeft - curLeft) * tail;
        float right = curRight + (nextRight - curRight) * head;
        float stretch = (right - left) / pill;
        float thickness = dot * (float) Math.max(0.6, Math.min(1.0, 1.0 / Math.pow(Math.max(1f, stretch), 0.55)));
        float mid = top + dot / 2f;
        paintActive.setAlpha(255);
        rect.set(left, mid - thickness / 2f, right, mid + thickness / 2f);
        canvas.drawRoundRect(rect, thickness / 2f, thickness / 2f, paintActive);
        // Round ends stay full-size where the ink still holds a step, so it looks pulled, not thin.
        if (stretch > 1.05f) {
            canvas.drawCircle(left + radius, mid, radius * (1f - 0.25f * tail), paintActive);
            canvas.drawCircle(right - radius, mid, radius * (0.75f + 0.25f * head), paintActive);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
