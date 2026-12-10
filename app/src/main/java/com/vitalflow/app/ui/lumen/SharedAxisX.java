package com.vitalflow.app.ui.lumen;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.Keyframe;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.transition.TransitionValues;
import androidx.transition.Visibility;

/**
 * The Lumen move into a deeper screen and back (plan §10.3, shared axis X): a short shift sideways
 * with a fade, not a full-width slide. Seekable, so the back gesture can preview it (predictive back).
 * {@code forward} is the direction of travel: true moves content towards the start (going deeper).
 */
public class SharedAxisX extends Visibility {

    /** Where the fade hands over from the leaving screen to the arriving one. */
    private static final float FADE_SPLIT = 0.35f;

    private final boolean forward;
    private final float distance;

    public SharedAxisX(boolean forward, float distancePx) {
        this.forward = forward;
        this.distance = distancePx;
    }

    @Override
    public boolean isSeekingSupported() {
        return true;
    }

    @Nullable
    @Override
    public Animator onAppear(@NonNull ViewGroup sceneRoot, @NonNull View view,
                             @Nullable TransitionValues startValues, @Nullable TransitionValues endValues) {
        // Fades in after the leaving screen has gone, so the two never show over each other.
        return move(view, forward ? distance : -distance, 0f, Keyframe.ofFloat(0f, 0f),
                Keyframe.ofFloat(FADE_SPLIT, 0f), Keyframe.ofFloat(1f, 1f));
    }

    @Nullable
    @Override
    public Animator onDisappear(@NonNull ViewGroup sceneRoot, @NonNull View view,
                                @Nullable TransitionValues startValues, @Nullable TransitionValues endValues) {
        // Gone within the first third; the arriving screen fades in after.
        return move(view, 0f, forward ? -distance : distance, Keyframe.ofFloat(0f, 1f),
                Keyframe.ofFloat(FADE_SPLIT, 0f), Keyframe.ofFloat(1f, 0f));
    }

    private static Animator move(View view, float fromX, float toX, Keyframe... alpha) {
        ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(view,
                PropertyValuesHolder.ofFloat(View.TRANSLATION_X, fromX, toX),
                PropertyValuesHolder.ofKeyframe(View.ALPHA, alpha));
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                view.setTranslationX(0f);
                view.setAlpha(1f);
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                view.setTranslationX(0f);
                view.setAlpha(1f);
            }
        });
        return a;
    }
}
