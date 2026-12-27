package com.vitalflow.app.ui.home;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.vitalflow.app.R;

/** The dialog to set a daily goal: water (Home), sleep or steps (their history pages). */
public final class GoalDialog {

    /** Reads what was typed; null when it is not an acceptable goal. */
    public interface Reader<T> {
        @Nullable
        T read(CharSequence text);
    }

    public interface OnSaved<T> {
        void saved(T goal);
    }

    private GoalDialog() {
    }

    /**
     * @param hue      icon colour; {@code wash} its disc
     * @param current  the goal now, as it would be typed
     * @param decimal  whether a decimal point may be typed (sleep hours)
     * @param invalid  shown under the field when the input is refused
     */
    @SuppressLint("InflateParams")
    public static <T> void show(Context context, @StringRes int title, @StringRes int hint, @DrawableRes int icon,
                         @ColorRes int hue, @ColorRes int wash, String current, boolean decimal,
                         @StringRes int invalid, Reader<T> reader, OnSaved<T> onSaved) {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_set_goal, null);
        AlertDialog dialog = new MaterialAlertDialogBuilder(context).setView(view).setCancelable(true).create();
        if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

        ((TextView) view.findViewById(R.id.tvGoalTitle)).setText(title);
        ((TextView) view.findViewById(R.id.tvGoalHint)).setText(hint);
        ImageView iconView = view.findViewById(R.id.imgGoalIcon);
        iconView.setImageResource(icon);
        iconView.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(context, hue)));
        iconView.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(context, wash)));

        TextInputLayout layout = view.findViewById(R.id.goalInputLayout);
        EditText field = view.findViewById(R.id.etGoalAmount);
        field.setInputType(decimal ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                : InputType.TYPE_CLASS_NUMBER);
        field.setText(current);
        field.setSelection(field.length());
        field.setContentDescription(context.getString(title));
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence t, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence t, int start, int before, int count) {
                layout.setError(null);
            }

            @Override
            public void afterTextChanged(android.text.Editable e) {
            }
        });

        view.findViewById(R.id.btnCancel).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btnSaveGoal).setOnClickListener(v -> {
            T goal = reader.read(field.getText());
            if (goal == null) {
                layout.setError(context.getString(invalid));
                return;
            }
            onSaved.saved(goal);
            dialog.dismiss();
        });
        dialog.show();
    }
}
