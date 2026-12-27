package com.vitalflow.app.ui.lumen;

import android.view.ViewGroup;
import android.view.animation.Interpolator;

import androidx.core.view.animation.PathInterpolatorCompat;
import androidx.fragment.app.Fragment;
import androidx.transition.Fade;
import androidx.transition.ChangeBounds;
import androidx.transition.Transition;
import androidx.transition.TransitionManager;
import androidx.transition.TransitionSet;

/**
 * Motion tokens and screen transitions (plan §10.2–10.3), in one place: no ad-hoc durations.
 * Transitions are seekable, so Android's back gesture previews the screen below; with the phone's
 * animations off, screens simply appear.
 */
public final class Motion {

    /** Durations (ms). */
    public static final long MICRO = 150, STANDARD = 300, LARGE = 420;

    /** Easing: standard, and emphasised for entering (decelerate) and leaving (accelerate). */
    public static final Interpolator STANDARD_EASE = PathInterpolatorCompat.create(0.2f, 0f, 0f, 1f);
    public static final Interpolator ENTER = PathInterpolatorCompat.create(0.05f, 0.7f, 0.1f, 1f);
    public static final Interpolator EXIT = PathInterpolatorCompat.create(0.3f, 0f, 0.8f, 0.15f);
    /** Even pace: a back gesture's preview moves exactly with the finger. */
    public static final Interpolator FOLLOW = new android.view.animation.LinearInterpolator();

    /** How far content shifts when moving into a deeper screen. */
    private static final float SHIFT_DP = 30f;

    private Motion() {
    }

    /** Main tabs: fade through (the old tab fades out quickly, the new one fades in). */
    public static void tab(Fragment f) {
        f.setEnterTransition(fadeIn());
        // Back from a deeper screen (or the back gesture's preview): the shared-axis move, so the
        // two screens hand over instead of showing on top of each other.
        f.setReenterTransition(timed(new SlideBack(shift(f)), STANDARD, 0, FOLLOW));
        f.setExitTransition(fadeOut());
        f.setReturnTransition(fadeOut());
    }

    /** A screen opened from another (Settings, Report, All readings): shared axis X in; back slides it away. */
    public static void drillDown(Fragment f) {
        float shift = shift(f);
        f.setEnterTransition(timed(new SharedAxisX(true, shift), STANDARD, 0, ENTER));
        // Back: it slides away whole, uncovering the screen below (also the back gesture's preview).
        f.setReturnTransition(timed(new SlideBack(shift), STANDARD, 0, FOLLOW));
        // When it opens a screen of its own, it steps aside the same way.
        f.setExitTransition(timed(new SharedAxisX(true, shift), STANDARD - 50, 0, EXIT));
        f.setReenterTransition(timed(new SlideBack(shift), STANDARD, 0, FOLLOW));
    }

    /** Sign-in and onboarding: a plain cross-fade. */
    public static void fade(Fragment f) {
        f.setEnterTransition(timed(new Fade(Fade.IN), STANDARD, 0, STANDARD_EASE));
        f.setExitTransition(timed(new Fade(Fade.OUT), MICRO, 0, STANDARD_EASE));
    }

    private static float shift(Fragment f) {
        return SHIFT_DP * f.getResources().getDisplayMetrics().density;
    }

    private static Transition fadeIn() {
        return timed(new Fade(Fade.IN), STANDARD - 90, 90, ENTER);
    }

    private static Transition fadeOut() {
        return timed(new Fade(Fade.OUT), 90, 0, EXIT);
    }

    private static Transition timed(Transition t, long duration, long delay, Interpolator easing) {
        t.setDuration(duration);
        t.setStartDelay(delay);
        t.setInterpolator(easing);
        return t;
    }

    /**
     * Call just before swapping what part of a page shows (a chart for another): what appears fades
     * in, what goes fades out, and everything below glides to its new place instead of jumping.
     */
    public static void swap(ViewGroup root) {
        TransitionSet set = new TransitionSet()
                .addTransition(new Fade(Fade.OUT))
                .addTransition(new ChangeBounds())
                .addTransition(new Fade(Fade.IN))
                .setOrdering(TransitionSet.ORDERING_TOGETHER);
        set.setDuration(STANDARD);
        set.setInterpolator(STANDARD_EASE);
        TransitionManager.beginDelayedTransition(root, set);
    }
}
