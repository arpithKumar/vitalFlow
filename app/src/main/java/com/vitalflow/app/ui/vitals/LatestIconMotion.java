package com.vitalflow.app.ui.vitals;

import android.animation.Keyframe;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.vectordrawable.graphics.drawable.Animatable2Compat;
import androidx.vectordrawable.graphics.drawable.AnimatedVectorDrawableCompat;

import com.vitalflow.app.R;

/**
 * Small life in the latest readings: the heart beats, the blood pressure trace draws itself like a
 * monitor, the oxygen lines drift, the scale sways as if settling. The empty state's heart beats
 * too. Runs only while the screen is shown, and not at all when the
 * phone's animations are turned off (the icons then stay still).
 */
final class LatestIconMotion {

    private static final long TRACE_REST_MS = 900;

    private final ImageView heart, trace, wind, scale, emptyHeart;
    private final Handler handler = new Handler(Looper.getMainLooper());
    @Nullable private ObjectAnimator beat, emptyBeat, drift, settle;
    @Nullable private AnimatedVectorDrawableCompat sweep;
    private boolean running;

    LatestIconMotion(ImageView heart, ImageView trace, ImageView wind, ImageView scale, ImageView emptyHeart) {
        this.emptyHeart = emptyHeart;
        this.heart = heart;
        this.trace = trace;
        this.wind = wind;
        this.scale = scale;
    }

    void start() {
        if (running || !ValueAnimator.areAnimatorsEnabled()) return;
        running = true;
        float dp = heart.getResources().getDisplayMetrics().density;

        // Lub-dub, then a rest.
        Keyframe[] k = {Keyframe.ofFloat(0f, 1f), Keyframe.ofFloat(0.10f, 1.18f), Keyframe.ofFloat(0.20f, 1f),
                Keyframe.ofFloat(0.30f, 1.12f), Keyframe.ofFloat(0.42f, 1f), Keyframe.ofFloat(1f, 1f)};
        beat = heartbeat(heart, k);
        emptyBeat = heartbeat(emptyHeart, k);

        drift = ObjectAnimator.ofFloat(wind, View.TRANSLATION_X, -1.5f * dp, 2.5f * dp);
        drift.setDuration(1600);
        drift.setInterpolator(new AccelerateDecelerateInterpolator());
        drift.setRepeatMode(ValueAnimator.REVERSE);
        drift.setRepeatCount(ValueAnimator.INFINITE);
        drift.start();

        // A small tip left and right that settles, then a rest.
        Keyframe[] tip = {Keyframe.ofFloat(0f, 0f), Keyframe.ofFloat(0.12f, -6f), Keyframe.ofFloat(0.26f, 4f),
                Keyframe.ofFloat(0.38f, -2f), Keyframe.ofFloat(0.48f, 0f), Keyframe.ofFloat(1f, 0f)};
        settle = ObjectAnimator.ofPropertyValuesHolder(scale, PropertyValuesHolder.ofKeyframe(View.ROTATION, tip));
        settle.setDuration(2600);
        settle.setRepeatCount(ValueAnimator.INFINITE);
        settle.start();

        sweep = AnimatedVectorDrawableCompat.create(trace.getContext(), R.drawable.avd_activity_trace);
        if (sweep != null) {
            trace.setImageDrawable(sweep);
            sweep.registerAnimationCallback(new Animatable2Compat.AnimationCallback() {
                @Override
                public void onAnimationEnd(@NonNull Drawable drawable) {
                    if (running) handler.postDelayed(() -> {
                        if (running && sweep != null) sweep.start();
                    }, TRACE_REST_MS);
                }
            });
            sweep.start();
        }
    }

    private static ObjectAnimator heartbeat(View view, Keyframe[] k) {
        ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(view,
                PropertyValuesHolder.ofKeyframe(View.SCALE_X, k), PropertyValuesHolder.ofKeyframe(View.SCALE_Y, k));
        a.setDuration(1400);
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.start();
        return a;
    }

    void stop() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        if (beat != null) beat.cancel();
        if (emptyBeat != null) emptyBeat.cancel();
        if (drift != null) drift.cancel();
        if (settle != null) settle.cancel();
        if (sweep != null) {
            sweep.clearAnimationCallbacks();
            sweep.stop();
        }
        beat = emptyBeat = drift = settle = null;
        emptyHeart.setScaleX(1f);
        emptyHeart.setScaleY(1f);
        scale.setRotation(0f);
        sweep = null;
        heart.setScaleX(1f);
        heart.setScaleY(1f);
        wind.setTranslationX(0f);
        trace.setImageResource(R.drawable.ic_tb_activity);
    }
}
