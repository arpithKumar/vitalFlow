package com.vitalflow.app.ui.lumen;

import android.animation.ValueAnimator;
import android.view.View;

import androidx.annotation.Nullable;

/**
 * A chart's grow-in: {@link #value()} runs 0 → 1 over {@link Motion#STANDARD} and the view redraws
 * each frame (drawing only; no layout). Instant when the phone's animations are off. A view calls
 * {@link #end()} from onDetachedFromWindow.
 */
public final class Reveal {

    private final View view;
    private float value = 1f;
    @Nullable private ValueAnimator animator;

    public Reveal(View view) {
        this.view = view;
    }

    public float value() {
        return value;
    }

    /** Starts again from 0, only once the view is on screen (before that it shows in full). */
    public void play() {
        if (!view.isLaidOut()) return;
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(Motion.STANDARD);
        animator.setInterpolator(Motion.STANDARD_EASE);
        animator.addUpdateListener(a -> {
            value = (float) a.getAnimatedValue();
            view.invalidate();
        });
        value = 0f;
        animator.start();
    }

    public void end() {
        if (animator != null) animator.end();
    }
}
