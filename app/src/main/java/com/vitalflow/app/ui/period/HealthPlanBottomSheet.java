package com.vitalflow.app.ui.period;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.TextViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.HealthPlan;
import com.vitalflow.app.databinding.LayoutBottomSheetHealthPlanBinding;
import com.vitalflow.app.utils.UiUtils;

import java.util.List;

/**
 * Today's plan, made by AI for the cycle day: summary, foods to eat more of and go easy on,
 * exercises (tap for steps) and relief tips. The plan travels in the arguments, so the sheet
 * survives rotation. Closes by ✕, Back, a swipe down or a tap outside.
 */
public class HealthPlanBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_PLAN = "plan";
    private static final String ARG_SUBTITLE = "subtitle";

    private LayoutBottomSheetHealthPlanBinding binding;

    /** The sheet for this plan; {@code subtitle} is "Day 14 · Ovulation phase" (null for none). */
    static HealthPlanBottomSheet newInstance(HealthPlan plan, @Nullable String subtitle) {
        Bundle args = new Bundle();
        args.putString(ARG_PLAN, new Gson().toJson(plan));
        args.putString(ARG_SUBTITLE, subtitle);
        HealthPlanBottomSheet sheet = new HealthPlanBottomSheet();
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(BottomSheetDialogFragment.STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = LayoutBottomSheetHealthPlanBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        HealthPlan plan = plan();
        if (plan == null) {
            dismiss();
            return;
        }
        String subtitle = requireArguments().getString(ARG_SUBTITLE);
        binding.tvPlanSubtitle.setText(subtitle);
        binding.tvPlanSubtitle.setVisibility(subtitle != null ? View.VISIBLE : View.GONE);

        binding.tvDaySummary.setText(plan.daySummary);
        binding.tvDaySummary.setVisibility(plan.daySummary != null && !plan.daySummary.isEmpty() ? View.VISIBLE : View.GONE);

        List<String> eat = plan.nutrition != null ? plan.nutrition.eat : null;
        List<String> avoid = plan.nutrition != null ? plan.nutrition.avoid : null;
        foods(binding.tvEatTitle, binding.groupEat, eat, R.drawable.ic_tb_check, R.color.lumen_wash_green, R.color.lumen_hue_green);
        foods(binding.tvAvoidTitle, binding.groupAvoid, avoid, R.drawable.ic_tb_ban, R.color.lumen_wash_amber, R.color.lumen_hue_amber);

        boolean moves = plan.workout != null && !plan.workout.isEmpty();
        binding.rowMoveTitle.setVisibility(moves ? View.VISIBLE : View.GONE);
        ExerciseAdapter adapter = new ExerciseAdapter();
        binding.recyclerExercises.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.recyclerExercises.setAdapter(adapter);
        if (moves) adapter.setData(plan.workout);

        boolean tips = plan.reliefTips != null && !plan.reliefTips.isEmpty();
        binding.tvTipsTitle.setVisibility(tips ? View.VISIBLE : View.GONE);
        if (tips) {
            for (String tip : plan.reliefTips) {
                if (tip != null && !tip.isEmpty()) binding.groupTips.addView(tip(tip));
            }
        }
    }

    @Nullable
    private HealthPlan plan() {
        String json = requireArguments().getString(ARG_PLAN);
        if (json == null) return null;
        try {
            return new Gson().fromJson(json, HealthPlan.class);
        } catch (JsonParseException e) {
            return null;
        }
    }

    private void foods(TextView title, ChipGroup group, @Nullable List<String> items, @DrawableRes int icon,
                       @ColorRes int wash, @ColorRes int hue) {
        boolean any = items != null && !items.isEmpty();
        title.setVisibility(any ? View.VISIBLE : View.GONE);
        group.setVisibility(any ? View.VISIBLE : View.GONE);
        if (!any) return;
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (String food : items) {
            if (food == null || food.isEmpty()) continue;
            Chip chip = (Chip) inflater.inflate(R.layout.item_wash_chip, group, false);
            chip.setText(food);
            chip.setChipBackgroundColor(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), wash)));
            chip.setChipIconResource(icon);
            chip.setChipIconTint(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), hue)));
            chip.setChipIconVisible(true);
            group.addView(chip);
        }
    }

    private TextView tip(String text) {
        TextView row = new TextView(requireContext());
        row.setText(text);
        row.setTextColor(ContextCompat.getColor(requireContext(), R.color.lumen_ink));
        row.setTextSize(14);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Math.round(4 * getResources().getDisplayMetrics().density);
        row.setPadding(0, pad, 0, pad);
        row.setCompoundDrawablePadding(pad * 2);
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_tb_leaf, 0, 0, 0);
        TextViewCompat.setCompoundDrawableTintList(row,
                ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.lumen_hue_green)));
        row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
