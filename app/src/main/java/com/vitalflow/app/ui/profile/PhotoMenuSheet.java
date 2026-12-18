package com.vitalflow.app.ui.profile;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.R;
import com.vitalflow.app.data.account.ProfilePhoto;
import com.vitalflow.app.utils.UiUtils;

import java.util.function.Consumer;

/**
 * Tapping the profile photo: Take a photo, Choose from your photos, Use your Google photo (Google
 * accounts, when it isn't already showing) and Remove photo (when there is one). Closes by Back, a
 * swipe down or a tap outside.
 */
public class PhotoMenuSheet extends BottomSheetDialogFragment {

    public enum Choice { TAKE, CHOOSE, GOOGLE, REMOVE }

    private static final String TAG = "PhotoMenu";
    private static final String REQUEST = "photo_menu";
    private static final String KEY = "choice";

    static void show(FragmentManager fm) {
        if (fm.isStateSaved() || fm.findFragmentByTag(TAG) != null) return;
        new PhotoMenuSheet().show(fm, TAG);
    }

    static void listen(FragmentManager fm, LifecycleOwner owner, Consumer<Choice> onChoice) {
        fm.setFragmentResultListener(REQUEST, owner, (key, result) -> {
            String c = result.getString(KEY);
            if (c != null) onChoice.accept(Choice.valueOf(c));
        });
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Context c = requireContext();
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackgroundResource(R.drawable.bg_sheet_top);
        int pad = Math.round(20 * dp);
        list.setPadding(pad, Math.round(12 * dp), pad, Math.round(16 * dp));

        View handle = new View(c);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Math.round(38 * dp), Math.round(4 * dp));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = Math.round(8 * dp);
        handle.setLayoutParams(hlp);
        handle.setBackgroundResource(R.drawable.shape_drag_handle);
        list.addView(handle);

        ProfilePhoto.Mode mode = ProfilePhoto.mode(c);
        list.addView(row(Choice.TAKE, R.drawable.ic_tb_camera, R.color.lumen_hue_violet, R.color.lumen_wash_violet,
                R.string.photo_menu_take, R.color.lumen_ink));
        list.addView(row(Choice.CHOOSE, R.drawable.ic_tb_photo, R.color.lumen_hue_blue, R.color.lumen_wash_blue,
                R.string.photo_menu_choose, R.color.lumen_ink));
        if (ProfilePhoto.googlePhoto() != null && mode != ProfilePhoto.Mode.GOOGLE) {
            list.addView(row(Choice.GOOGLE, R.drawable.ic_google, 0, R.color.lumen_wash_green,
                    R.string.photo_menu_google, R.color.lumen_ink));
        }
        if (mode != ProfilePhoto.Mode.NONE) {
            list.addView(row(Choice.REMOVE, R.drawable.ic_tb_trash, R.color.lumen_hue_rose, R.color.lumen_wash_rose,
                    R.string.photo_menu_remove, R.color.lumen_signal_text));
        }
        return list;
    }

    private View row(Choice choice, int icon, int hue, int wash, int label, int textColor) {
        Context c = requireContext();
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Math.round(56 * dp));
        TypedValue ripple = new TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        row.setBackgroundResource(ripple.resourceId);
        row.setFocusable(true);
        row.setClickable(true);

        ImageView ic = new ImageView(c);
        int size = Math.round(38 * dp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        lp.setMarginEnd(Math.round(14 * dp));
        ic.setLayoutParams(lp);
        ic.setBackgroundResource(R.drawable.bg_lumen_circle);
        ic.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(c, wash)));
        int p = Math.round(9 * dp);
        ic.setPadding(p, p, p, p);
        ic.setImageResource(icon);
        if (hue != 0) ic.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(c, hue)));
        ic.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(ic);

        TextView text = new TextView(c);
        text.setText(label);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        text.setTextColor(ContextCompat.getColor(c, textColor));
        row.addView(text);

        row.setOnClickListener(v -> {
            Bundle result = new Bundle();
            result.putString(KEY, choice.name());
            getParentFragmentManager().setFragmentResult(REQUEST, result);
            dismiss();
        });
        return row;
    }
}
