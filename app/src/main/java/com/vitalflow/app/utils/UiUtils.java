package com.vitalflow.app.utils;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.snackbar.Snackbar;
import com.vitalflow.app.R;
import com.vitalflow.app.ui.main.FloatingBars;

public class UiUtils {

    public static void showCustomSnackbar(
            View rootView,
            Context context,
            String message,
            int backgroundColor,
            int actionTextColor,
            int iconResId,
            View anchorView,
            View.OnClickListener onUndo) {
        showCustomSnackbar(rootView, context, message, backgroundColor, actionTextColor, iconResId, anchorView,
                "UNDO", onUndo);
    }

    /** The same message with a named action (for example "See examples") instead of Undo. */
    public static void showCustomSnackbar(
            View rootView,
            Context context,
            String message,
            int backgroundColor,
            int actionTextColor,
            int iconResId,
            View anchorView,
            String actionLabel,
            View.OnClickListener action) {

        // The dock and bar may have stepped aside while scrolling; bring them back so they can't
        // slide over the message (and its Undo) a moment later.
        Context host = rootView.getContext();
        while (host instanceof android.content.ContextWrapper && !(host instanceof FloatingBars)) {
            Context base = ((android.content.ContextWrapper) host).getBaseContext();
            if (base == host) break;
            host = base;
        }
        if (host instanceof FloatingBars) ((FloatingBars) host).showBarsNow();

        // Long enough to read and reach Undo.
        Snackbar snackbar = Snackbar.make(rootView, message, action != null ? 6000 : 4000);
        View view = snackbar.getView();
        view.setBackgroundTintList(null);

        float d = context.getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(28f * d);
        bg.setColor(backgroundColor);
        view.setBackground(bg);

        // Sit just above a button at the bottom of the screen, or else above the dock or the bar
        // when they are on screen, so the message never covers them or the middle of the page.
        if (anchorView != null) snackbar.setAnchorView(anchorView);
        else {
            View floating = onScreen(rootView.getRootView().findViewById(R.id.dock));
            if (floating == null) floating = onScreen(rootView.getRootView().findViewById(R.id.nav_card));
            if (floating != null) snackbar.setAnchorView(floating);
        }

        int textColor = ReadableText.isDark(backgroundColor) ? Color.WHITE
                : ContextCompat.getColor(context, R.color.text_primary);
        snackbar.setTextColor(textColor);
        snackbar.setActionTextColor(actionTextColor);

        TextView tvMessage = view.findViewById(com.google.android.material.R.id.snackbar_text);
        Drawable icon = ContextCompat.getDrawable(context, iconResId);
        if (icon != null) {
            int iconSize = (int) (24 * d);
            icon.setBounds(0, 0, iconSize, iconSize);
            DrawableCompat.setTint(icon, textColor);
            tvMessage.setCompoundDrawables(icon, null, null, null);
            tvMessage.setCompoundDrawablePadding((int) (12 * d));
        }

        TextView btnAction = view.findViewById(com.google.android.material.R.id.snackbar_action);
        Drawable arrowIcon = ContextCompat.getDrawable(context, R.drawable.ic_arrow_right);
        if (arrowIcon != null) {
            int arrowSize = (int) (18 * d);
            arrowIcon.setBounds(0, 0, arrowSize, arrowSize);
            DrawableCompat.setTint(arrowIcon, actionTextColor);
            btnAction.setCompoundDrawables(null, null, arrowIcon, null);
            btnAction.setCompoundDrawablePadding((int) (4 * d));
        }

        // Only offer the action when there is something to do.
        if (action != null) snackbar.setAction(actionLabel, action);
        snackbar.show();
    }

    /** Material's guideline width for a bottom sheet on a large screen. */
    private static final int SHEET_MAX_WIDTH_DP = 640;

    /**
     * Opens a bottom sheet at its full height and skips the half-open state. Without this, a sheet on a
     * short screen (landscape) opens collapsed and shows little more than its title.
     * Call from the sheet's onStart().
     */
    public static void expandFully(com.google.android.material.bottomsheet.BottomSheetDialogFragment sheet) {
        android.app.Dialog dialog = sheet.getDialog();
        if (!(dialog instanceof com.google.android.material.bottomsheet.BottomSheetDialog)) return;
        com.google.android.material.bottomsheet.BottomSheetBehavior<?> behavior =
                ((com.google.android.material.bottomsheet.BottomSheetDialog) dialog).getBehavior();
        behavior.setSkipCollapsed(true);
        behavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        // On a wide screen (landscape, tablet) keep it a readable width, centred, instead of stretching
        // edge to edge with uneven gaps beside the system bars.
        behavior.setMaxWidth(Math.round(SHEET_MAX_WIDTH_DP * sheet.getResources().getDisplayMetrics().density));
        keepAboveSystemBars(sheet.getView());
    }

    /**
     * The sheet is drawn edge to edge, so its bottom would sit under the navigation buttons (and
     * under the keyboard while typing). Pads its content by that much, on top of its own padding, so
     * the last button stays visible and the sheet's colour still runs to the bottom of the screen.
     */
    private static void keepAboveSystemBars(@Nullable View content) {
        padBottomFor(content, WindowInsetsCompat.Type.navigationBars() | WindowInsetsCompat.Type.ime());
    }

    /**
     * The end of a main screen's content clears the floating bar ({@code tab_content_end_space}), but
     * the bar itself sits above the system navigation, so the content must also clear that: tall with
     * three buttons, a sliver with the gesture handle. Adds it to the view's own bottom padding.
     */
    public static void clearNavigationBar(@Nullable View content) {
        padBottomFor(content, WindowInsetsCompat.Type.navigationBars());
    }

    private static void padBottomFor(@Nullable View content, int types) {
        if (content == null || content.getTag(R.id.tag_sheet_base_padding) != null) return;
        final int base = content.getPaddingBottom();
        content.setTag(R.id.tag_sheet_base_padding, base);
        ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
            Insets bottom = insets.getInsets(types);
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), base + bottom.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(content);
    }

    /** The view if it is showing and not slid away (the dock and bar step aside while scrolling). */
    @Nullable
    private static View onScreen(@Nullable View v) {
        return v != null && v.isShown() && v.getTranslationY() == 0f ? v : null;
    }
}
