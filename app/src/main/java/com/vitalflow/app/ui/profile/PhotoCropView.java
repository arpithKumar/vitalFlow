package com.vitalflow.app.ui.profile;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * The photo under a circle: drag to move, pinch (or {@link #setZoom}) to zoom. The photo always
 * covers the circle. {@link #crop} returns what's inside it, as a square.
 */
public class PhotoCropView extends View {

    /** Zoom from "just covers the circle" (1) up to 4 times that. */
    public static final float MAX_ZOOM = 4f;

    public interface ZoomListener {
        void onZoom(float zoom);
    }

    private final Paint photoPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path hole = new Path();
    private final RectF circle = new RectF();
    private final ScaleGestureDetector pinch;
    @Nullable private Bitmap photo;
    @Nullable private ZoomListener zoomListener;
    private float zoom = 1f;
    /** Photo centre, in view pixels. */
    private float cx, cy;
    private float lastX, lastY;

    public PhotoCropView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        shade.setColor(Color.argb(150, 0, 0, 0));
        ring.setStyle(Paint.Style.STROKE);
        ring.setColor(Color.WHITE);
        ring.setStrokeWidth(2 * getResources().getDisplayMetrics().density);
        pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(@NonNull ScaleGestureDetector d) {
                setZoom(zoom * d.getScaleFactor());
                if (zoomListener != null) zoomListener.onZoom(zoom);
                return true;
            }
        });
    }

    public void setPhoto(Bitmap bitmap) {
        photo = bitmap;
        reset();
    }

    public void setZoomListener(@Nullable ZoomListener listener) {
        zoomListener = listener;
    }

    public void reset() {
        zoom = 1f;
        cx = getWidth() / 2f;
        cy = getHeight() / 2f;
        invalidate();
    }

    public float getZoom() {
        return zoom;
    }

    public void setZoom(float value) {
        zoom = Math.max(1f, Math.min(MAX_ZOOM, value));
        keepCovered();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        float r = Math.min(w, h) * 0.4f;
        circle.set(w / 2f - r, h / 2f - r, w / 2f + r, h / 2f + r);
        hole.reset();
        hole.addRect(0, 0, w, h, Path.Direction.CW);
        hole.addCircle(w / 2f, h / 2f, r, Path.Direction.CCW);
        cx = w / 2f;
        cy = h / 2f;
    }

    /** Photo pixels per view pixel at zoom 1: the photo's shorter side spans the circle. */
    private float baseScale() {
        if (photo == null) return 1f;
        return circle.width() / Math.min(photo.getWidth(), photo.getHeight());
    }

    private void keepCovered() {
        if (photo == null) return;
        float s = baseScale() * zoom;
        float halfW = photo.getWidth() * s / 2f, halfH = photo.getHeight() * s / 2f;
        cx = Math.max(circle.right - halfW, Math.min(circle.left + halfW, cx));
        cy = Math.max(circle.bottom - halfH, Math.min(circle.top + halfH, cy));
    }

    private Matrix matrix() {
        Matrix m = new Matrix();
        if (photo == null) return m;
        float s = baseScale() * zoom;
        m.postTranslate(-photo.getWidth() / 2f, -photo.getHeight() / 2f);
        m.postScale(s, s);
        m.postTranslate(cx, cy);
        return m;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (photo == null) return;
        canvas.drawBitmap(photo, matrix(), photoPaint);
        canvas.drawPath(hole, shade);
        canvas.drawOval(circle, ring);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        pinch.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                lastX = e.getX();
                lastY = e.getY();
            }
            case MotionEvent.ACTION_MOVE -> {
                if (!pinch.isInProgress() && e.getPointerCount() == 1) {
                    cx += e.getX() - lastX;
                    cy += e.getY() - lastY;
                    keepCovered();
                    invalidate();
                }
                lastX = e.getX();
                lastY = e.getY();
            }
            case MotionEvent.ACTION_POINTER_UP -> {
                int keep = e.getActionIndex() == 0 ? 1 : 0;
                lastX = e.getX(keep);
                lastY = e.getY(keep);
            }
            case MotionEvent.ACTION_UP -> performClick();
            default -> {
            }
        }
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    /** What's inside the circle, {@code size} pixels square. */
    @Nullable
    public Bitmap crop(int size) {
        if (photo == null) return null;
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(Color.WHITE);
        Matrix m = matrix();
        m.postTranslate(-circle.left, -circle.top);
        float k = size / circle.width();
        m.postScale(k, k);
        c.drawBitmap(photo, m, photoPaint);
        return out;
    }
}
