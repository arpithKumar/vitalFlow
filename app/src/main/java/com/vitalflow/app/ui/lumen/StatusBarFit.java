package com.vitalflow.app.ui.lumen;

import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

/**
 * For a tab whose page runs up behind the status bar (its waves show there): the content starts
 * below the bar, and a paper strip fades in behind the clock once the page scrolls, so text never
 * runs under it. The pull-to-refresh spinner also starts below the bar.
 */
public final class StatusBarFit {

    private StatusBarFit() {
    }

    /**
     * For a tab whose header stays put while a list scrolls under it (Meds): the header starts
     * below the status bar, and so does the refresh spinner.
     */
    public static void padTop(View root, View header, SwipeRefreshLayout refresh) {
        int basePadding = header.getPaddingTop();
        int spinnerEnd = refresh.getProgressViewEndOffset();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            header.setPadding(header.getPaddingLeft(), basePadding + top, header.getPaddingRight(), header.getPaddingBottom());
            refresh.setProgressViewOffset(false, top, top + spinnerEnd);
            return insets;
        });
    }

    /** {@code refresh} is null on pages without pull to refresh (Report, Settings). */
    public static void apply(View root, View content, View scrim, NestedScrollView scroll, @Nullable SwipeRefreshLayout refresh) {
        int basePadding = content.getPaddingTop();
        if (refresh != null) {
            // Lumen pull-to-refresh: the action colour on a card-coloured disc.
            refresh.setColorSchemeResources(com.vitalflow.app.R.color.lumen_action);
            refresh.setProgressBackgroundColorSchemeResource(com.vitalflow.app.R.color.lumen_card);
        }
        int spinnerEnd = refresh != null ? refresh.getProgressViewEndOffset() : 0;
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            content.setPadding(content.getPaddingLeft(), basePadding + top, content.getPaddingRight(), content.getPaddingBottom());
            ViewGroup.LayoutParams lp = scrim.getLayoutParams();
            if (lp.height != top) {
                lp.height = top;
                scrim.setLayoutParams(lp);
            }
            if (refresh != null) refresh.setProgressViewOffset(false, top, top + spinnerEnd);
            return insets;
        });
        float fadeOver = 24 * root.getResources().getDisplayMetrics().density;
        scroll.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener)
                (sv, x, y, oldX, oldY) -> scrim.setAlpha(Math.min(1f, y / fadeOver)));
    }
}
