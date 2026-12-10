package com.vitalflow.app.ui.lumen;

import android.graphics.Rect;
import android.view.TouchDelegate;
import android.view.View;

/**
 * Small controls that must stay small to look right (a pencil badge on the avatar) still get a
 * 48 dp area to touch: the parent passes taps around the control to it. Screen readers and the
 * accessibility checks count that area.
 */
public final class TouchTargets {

    private static final int MIN_DP = 48;

    private TouchTargets() {
    }

    /** Widens {@code view}'s touch area to at least 48 dp each way (its parent must hold no other delegate). */
    public static void atLeast48dp(View view) {
        View parent = (View) view.getParent();
        if (parent == null) return;
        parent.post(() -> {
            Rect area = new Rect();
            view.getHitRect(area);
            int min = Math.round(MIN_DP * view.getResources().getDisplayMetrics().density);
            int dx = Math.max(0, (min - area.width() + 1) / 2);
            int dy = Math.max(0, (min - area.height() + 1) / 2);
            area.inset(-dx, -dy);
            parent.setTouchDelegate(new TouchDelegate(area, view));
        });
    }
}
