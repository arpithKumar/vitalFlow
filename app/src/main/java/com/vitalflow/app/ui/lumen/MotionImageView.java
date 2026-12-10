package com.vitalflow.app.ui.lumen;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.util.FloatProperty;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageView;

/**
 * An icon that moves inside its own box: the heartbeat, a sway, a bob, a twinkle. The motion is
 * applied while drawing, not to the view, because animating a view's size, position, rotation or
 * transparency makes Android send an accessibility update every frame (with TalkBack or any
 * accessibility service on, the screen never went idle). Give the view some padding so the icon
 * has room to move. Animate with {@link #SCALE}, {@link #ROTATION}, {@link #SHIFT_X},
 * {@link #SHIFT_Y} and {@link #FADE}; {@link #rest()} puts it back.
 */
public class MotionImageView extends AppCompatImageView {

    private float scale = 1f, rotation, shiftX, shiftY, fade = 1f;

    public MotionImageView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    /** Back to still. */
    public void rest() {
        scale = 1f;
        rotation = shiftX = shiftY = 0f;
        fade = 1f;
        setImageAlpha(255);
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        boolean moved = scale != 1f || rotation != 0f || shiftX != 0f || shiftY != 0f;
        if (!moved) {
            super.onDraw(canvas);
            return;
        }
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        int save = canvas.save();
        canvas.translate(shiftX, shiftY);
        canvas.rotate(rotation, cx, cy);
        canvas.scale(scale, scale, cx, cy);
        super.onDraw(canvas);
        canvas.restoreToCount(save);
    }

    /** Grows or shrinks the icon around its centre (1 = as drawn). */
    public static final FloatProperty<MotionImageView> SCALE = new FloatProperty<>("motionScale") {
        @Override
        public void setValue(MotionImageView v, float value) {
            v.scale = value;
            v.invalidate();
        }

        @Override
        public Float get(MotionImageView v) {
            return v.scale;
        }
    };

    /** Turns the icon around its centre, in degrees. */
    public static final FloatProperty<MotionImageView> ROTATION = new FloatProperty<>("motionRotation") {
        @Override
        public void setValue(MotionImageView v, float value) {
            v.rotation = value;
            v.invalidate();
        }

        @Override
        public Float get(MotionImageView v) {
            return v.rotation;
        }
    };

    /** Moves the icon sideways, in pixels. */
    public static final FloatProperty<MotionImageView> SHIFT_X = new FloatProperty<>("motionShiftX") {
        @Override
        public void setValue(MotionImageView v, float value) {
            v.shiftX = value;
            v.invalidate();
        }

        @Override
        public Float get(MotionImageView v) {
            return v.shiftX;
        }
    };

    /** Moves the icon up or down, in pixels. */
    public static final FloatProperty<MotionImageView> SHIFT_Y = new FloatProperty<>("motionShiftY") {
        @Override
        public void setValue(MotionImageView v, float value) {
            v.shiftY = value;
            v.invalidate();
        }

        @Override
        public Float get(MotionImageView v) {
            return v.shiftY;
        }
    };

    /** The icon's opacity, 0 to 1 (the view itself stays fully shown). */
    public static final FloatProperty<MotionImageView> FADE = new FloatProperty<>("motionFade") {
        @Override
        public void setValue(MotionImageView v, float value) {
            v.fade = value;
            v.setImageAlpha(Math.round(255 * Math.max(0f, Math.min(1f, value))));
        }

        @Override
        public Float get(MotionImageView v) {
            return v.fade;
        }
    };
}
