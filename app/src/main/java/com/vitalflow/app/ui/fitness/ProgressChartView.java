package com.vitalflow.app.ui.fitness;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.customview.widget.ExploreByTouchHelper;

import com.vitalflow.app.R;
import com.vitalflow.app.data.fitness.ProgressSeries;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * An exercise's heaviest set each session as a line with dots; a new best is a gold dot. Each point
 * is its own item for screen readers.
 */
public class ProgressChartView extends View {

    private final float dp;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gold = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Access access;
    private List<ProgressSeries.Point> points = new ArrayList<>();
    @Nullable private IntFunction<String> label;
    private double low, high;

    public ProgressChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2.5f * dp);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setColor(ContextCompat.getColor(context, R.color.lumen_hue_green));
        dot.setColor(ContextCompat.getColor(context, R.color.lumen_hue_green));
        gold.setColor(ContextCompat.getColor(context, R.color.lumen_hue_amber));
        grid.setColor(ContextCompat.getColor(context, R.color.lumen_hairline));
        grid.setStrokeWidth(dp);
        access = new Access();
        ViewCompat.setAccessibilityDelegate(this, access);
        setFocusable(true);
    }

    public void setPoints(List<ProgressSeries.Point> points, IntFunction<String> label) {
        this.points = new ArrayList<>(points);
        this.label = label;
        low = Double.MAX_VALUE;
        high = -Double.MAX_VALUE;
        for (ProgressSeries.Point p : points) {
            low = Math.min(low, p.kg());
            high = Math.max(high, p.kg());
        }
        double pad = Math.max(2.5, (high - low) * 0.15);
        low = Math.max(0, low - pad);
        high = high + pad;
        access.invalidateRoot();
        invalidate();
    }

    private float top() {
        return 12 * dp;
    }

    private float bottom() {
        return getHeight() - 12 * dp;
    }

    private float x(int i) {
        float l = 16 * dp, r = getWidth() - 16 * dp;
        return points.size() == 1 ? (l + r) / 2f : l + (r - l) * i / (points.size() - 1f);
    }

    private float y(double kg) {
        double span = high - low;
        return (float) (bottom() - (span <= 0 ? 0.5 : (kg - low) / span) * (bottom() - top()));
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        super.onDraw(c);
        for (int i = 0; i <= 3; i++) {
            float gy = top() + (bottom() - top()) * i / 3f;
            c.drawLine(0, gy, getWidth(), gy, grid);
        }
        if (points.isEmpty()) return;
        path.reset();
        for (int i = 0; i < points.size(); i++) {
            float px = x(i), py = y(points.get(i).kg());
            if (i == 0) path.moveTo(px, py);
            else path.lineTo(px, py);
        }
        if (points.size() > 1) c.drawPath(path, line);
        for (int i = 0; i < points.size(); i++) {
            ProgressSeries.Point p = points.get(i);
            c.drawCircle(x(i), y(p.kg()), (p.best() ? 6 : 4) * dp, p.best() ? gold : dot);
        }
    }

    private int nearest(float px) {
        int best = 0;
        for (int i = 1; i < points.size(); i++) if (Math.abs(x(i) - px) < Math.abs(x(best) - px)) best = i;
        return best;
    }

    @Override
    protected boolean dispatchHoverEvent(MotionEvent event) {
        return access.dispatchHoverEvent(event) || super.dispatchHoverEvent(event);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        return access.dispatchKeyEvent(event) || super.dispatchKeyEvent(event);
    }

    @Override
    protected void onFocusChanged(boolean gainFocus, int direction, @Nullable Rect previouslyFocused) {
        super.onFocusChanged(gainFocus, direction, previouslyFocused);
        access.onFocusChanged(gainFocus, direction, previouslyFocused);
    }

    private final class Access extends ExploreByTouchHelper {
        Access() {
            super(ProgressChartView.this);
        }

        @Override
        protected int getVirtualViewAt(float px, float py) {
            return points.isEmpty() ? HOST_ID : nearest(px);
        }

        @Override
        protected void getVisibleVirtualViews(List<Integer> ids) {
            for (int i = 0; i < points.size(); i++) ids.add(i);
        }

        // ExploreByTouchHelper still requires bounds in the parent for each virtual item.
        @SuppressWarnings("deprecation")
        @Override
        protected void onPopulateNodeForVirtualView(int id, @NonNull AccessibilityNodeInfoCompat node) {
            if (id >= points.size() || getWidth() == 0) {
                node.setContentDescription("");
                node.setBoundsInParent(new Rect(0, 0, 1, 1));
                return;
            }
            node.setContentDescription(label != null ? label.apply(id) : "");
            float half = points.size() > 1 ? Math.max(8 * dp, (x(1) - x(0)) / 2f) : 24 * dp;
            int cx = Math.round(x(id));
            node.setBoundsInParent(new Rect(Math.max(0, cx - Math.round(half)), Math.round(top()),
                    Math.min(getWidth(), cx + Math.round(half)), Math.round(bottom())));
        }

        @Override
        protected boolean onPerformActionForVirtualView(int id, int action, @Nullable Bundle arguments) {
            return false;
        }
    }
}
