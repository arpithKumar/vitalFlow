package com.vitalflow.app.ui.period;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.HealthPlan;
import com.vitalflow.app.databinding.ItemExerciseBinding;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The exercises of Today's plan; tapping one shows or hides its steps. */
public class ExerciseAdapter extends RecyclerView.Adapter<ExerciseAdapter.Holder> {

    private final List<HealthPlan.Exercise> exercises = new ArrayList<>();
    private final Set<Integer> expanded = new HashSet<>();

    /** The plan's exercises (set once, when the sheet opens). */
    public void setData(List<HealthPlan.Exercise> list) {
        int old = exercises.size();
        exercises.clear();
        expanded.clear();
        notifyItemRangeRemoved(0, old);
        for (HealthPlan.Exercise e : list) {
            if (e != null && e.name != null) exercises.add(e);
        }
        notifyItemRangeInserted(0, exercises.size());
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemExerciseBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        HealthPlan.Exercise item = exercises.get(position);
        ItemExerciseBinding b = holder.binding;
        Context ctx = b.getRoot().getContext();

        b.tvExName.setText(item.name);
        String category = item.category != null ? item.category : "";
        String duration = item.duration != null ? item.duration : "";
        b.tvExDetail.setText(category.isEmpty() ? duration : duration.isEmpty() ? category
                : ctx.getString(R.string.plan_exercise_detail, category, duration));
        Look look = Look.of(category);
        b.imgCategory.setImageResource(look.icon);
        b.imgCategory.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, look.wash)));
        b.imgCategory.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, look.hue)));

        b.containerSteps.removeAllViews();
        List<String> steps = item.steps != null ? item.steps : new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) b.containerSteps.addView(step(ctx, b.containerSteps, i + 1, steps.get(i)));

        boolean open = expanded.contains(position);
        b.containerSteps.setVisibility(open && !steps.isEmpty() ? View.VISIBLE : View.GONE);
        b.imgExpand.setVisibility(steps.isEmpty() ? View.GONE : View.VISIBLE);
        b.imgExpand.setRotation(open ? 180 : 0);
        b.rowExercise.setOnClickListener(steps.isEmpty() ? null : v -> {
            int at = holder.getBindingAdapterPosition();
            if (at == RecyclerView.NO_POSITION) return;
            if (!expanded.remove(at)) expanded.add(at);
            notifyItemChanged(at);
        });
        b.rowExercise.setClickable(!steps.isEmpty());
        ViewCompat.replaceAccessibilityAction(b.rowExercise, AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                steps.isEmpty() ? null : ctx.getString(open ? R.string.plan_hide_steps : R.string.plan_show_steps), null);
    }

    private static TextView step(Context ctx, ViewGroup parent, int number, String text) {
        TextView row = new TextView(ctx);
        row.setText(String.format(Locale.getDefault(), "%d.  %s", number, text));
        row.setTextColor(ContextCompat.getColor(ctx, R.color.lumen_ink));
        row.setTextSize(14);
        row.setLineSpacing(0, 1.2f);
        row.setPadding(0, 0, 0, Math.round(4 * ctx.getResources().getDisplayMetrics().density));
        row.setLayoutParams(new ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    /** Icon and colours by the plan's category (Yoga, Cardio, Strength; anything else is general). */
    private enum Look {
        YOGA(R.drawable.ic_tb_yoga, R.color.lumen_wash_violet, R.color.lumen_hue_violet),
        CARDIO(R.drawable.ic_tb_bike, R.color.lumen_wash_blue, R.color.lumen_hue_blue),
        STRENGTH(R.drawable.ic_tb_barbell, R.color.lumen_wash_amber, R.color.lumen_hue_amber),
        OTHER(R.drawable.ic_tb_activity, R.color.lumen_wash_green, R.color.lumen_hue_green);

        final int icon, wash, hue;

        Look(int icon, int wash, int hue) {
            this.icon = icon;
            this.wash = wash;
            this.hue = hue;
        }

        static Look of(String category) {
            String c = category.toLowerCase(Locale.ROOT);
            if (c.contains("yoga") || c.contains("stretch")) return YOGA;
            if (c.contains("cardio") || c.contains("walk") || c.contains("run")) return CARDIO;
            if (c.contains("strength")) return STRENGTH;
            return OTHER;
        }
    }

    @Override
    public int getItemCount() {
        return exercises.size();
    }

    public static class Holder extends RecyclerView.ViewHolder {
        final ItemExerciseBinding binding;

        public Holder(ItemExerciseBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
