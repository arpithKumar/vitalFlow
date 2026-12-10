package com.vitalflow.app.ui.lumen;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.transition.TransitionValues;
import androidx.transition.Visibility;

/**
 * Going back (Back, the back arrow, or the back gesture's preview): the screen you leave stays
 * solid and slides off to the end, uncovering the previous screen, which eases in from a short
 * shift. Nothing is half-transparent, so the two screens never blur together. Seekable.
 */
public class SlideBack extends Visibility {

    private final float shift;

    /** @param shiftPx how far the uncovered screen eases in from */
    public SlideBack(float shiftPx) {
        this.shift = shiftPx;
    }

    @Override
    public boolean isSeekingSupported() {
        return true;
    }

    @Nullable
    @Override
    public Animator onAppear(@NonNull ViewGroup sceneRoot, @NonNull View view,
                             @Nullable TransitionValues startValues, @Nullable TransitionValues endValues) {
        return slide(view, -shift, 0f);
    }

    @Nullable
    @Override
    public Animator onDisappear(@NonNull ViewGroup sceneRoot, @NonNull View view,
                                @Nullable TransitionValues startValues, @Nullable TransitionValues endValues) {
        float width = sceneRoot.getWidth() > 0 ? sceneRoot.getWidth() : view.getWidth();
        boolean rtl = sceneRoot.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        return slide(view, 0f, rtl ? -width : width);
    }

    private static Animator slide(View view, float from, float to) {
        ObjectAnimator a = ObjectAnimator.ofFloat(view, View.TRANSLATION_X, from, to);
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                view.setTranslationX(0f);
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                view.setTranslationX(0f);
            }
        });
        return a;
    }
}
