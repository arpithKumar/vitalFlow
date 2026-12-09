package com.vitalflow.app.ui.main;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.NestedScrollingParent3;
import androidx.core.view.NestedScrollingParentHelper;
import androidx.core.view.ViewCompat;

/**
 * Holds the screens and reports which way the user is scrolling, so the floating bar and dock can
 * step aside while reading and come back when scrolling up. It only listens: every scroll stays
 * with the screen, which receives it in full.
 */
public class ScrollWatchFrame extends FrameLayout implements NestedScrollingParent3 {

    /**
     * Told the vertical distance of each scroll step (positive is down the page), and whether the
     * page has reached its end.
     */
    public interface Listener {
        void onScrolled(int dy, boolean atEnd);
    }

    private final NestedScrollingParentHelper helper = new NestedScrollingParentHelper(this);
    @Nullable private Listener listener;

    public ScrollWatchFrame(@NonNull Context context) {
        super(context);
    }

    public ScrollWatchFrame(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    @Override
    public boolean onStartNestedScroll(@NonNull android.view.View child, @NonNull android.view.View target, int axes, int type) {
        return (axes & ViewCompat.SCROLL_AXIS_VERTICAL) != 0;
    }

    @Override
    public void onNestedScrollAccepted(@NonNull android.view.View child, @NonNull android.view.View target, int axes, int type) {
        helper.onNestedScrollAccepted(child, target, axes, type);
    }

    @Override
    public void onStopNestedScroll(@NonNull android.view.View target, int type) {
        helper.onStopNestedScroll(target, type);
    }

    @Override
    public void onNestedScroll(@NonNull android.view.View target, int dxConsumed, int dyConsumed,
                               int dxUnconsumed, int dyUnconsumed, int type, @NonNull int[] consumed) {
        report(target, dyConsumed, dyUnconsumed);
    }

    @Override
    public void onNestedScroll(@NonNull android.view.View target, int dxConsumed, int dyConsumed,
                               int dxUnconsumed, int dyUnconsumed, int type) {
        report(target, dyConsumed, dyUnconsumed);
    }

    @Override
    public void onNestedPreScroll(@NonNull android.view.View target, int dx, int dy, @NonNull int[] consumed, int type) {
        // Nothing is consumed here; the movement is reported once the screen has scrolled.
    }

    @Override
    public int getNestedScrollAxes() {
        return helper.getNestedScrollAxes();
    }

    /** A push down at the very end (nothing left to scroll) counts too, so the end is always noticed. */
    private void report(android.view.View target, int dyConsumed, int dyUnconsumed) {
        int dy = dyConsumed != 0 ? dyConsumed : dyUnconsumed;
        if (dy != 0 && listener != null) listener.onScrolled(dy, !target.canScrollVertically(1));
    }
}
