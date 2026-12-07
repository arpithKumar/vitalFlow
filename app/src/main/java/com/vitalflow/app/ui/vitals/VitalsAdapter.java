package com.vitalflow.app.ui.vitals;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.databinding.ItemVitalBinding;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Recent logs: one row per reading, newest first. A tap shows the reading in the chart; swiping
 * left (or the screen reader's "Delete reading" action) deletes it, with Undo.
 */
public class VitalsAdapter extends RecyclerView.Adapter<VitalsAdapter.VitalViewHolder> {

    public interface OnReadingTapped {
        void onTapped(Vital vital);
    }

    public interface OnDelete {
        void onDelete(Vital vital);
    }

    private List<Vital> list = new ArrayList<>();
    private final OnReadingTapped onTapped;
    private final OnDelete onDelete;

    public VitalsAdapter(OnReadingTapped onTapped, OnDelete onDelete) {
        this.onTapped = onTapped;
        this.onDelete = onDelete;
    }

    Vital item(int position) {
        return list.get(position);
    }

    public void updateData(List<Vital> newList) {
        List<Vital> oldList = this.list;
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return oldList.size();
            }

            @Override
            public int getNewListSize() {
                return newList.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPos, int newPos) {
                Vital o = oldList.get(oldPos);
                Vital n = newList.get(newPos);
                return o.getTimestamp() == n.getTimestamp() && Objects.equals(o.getType(), n.getType());
            }

            @Override
            public boolean areContentsTheSame(int oldPos, int newPos) {
                Vital o = oldList.get(oldPos);
                Vital n = newList.get(newPos);
                return Objects.equals(o.getValue1(), n.getValue1()) && Objects.equals(o.getValue2(), n.getValue2())
                        && Objects.equals(o.getContextTags(), n.getContextTags())
                        && Objects.equals(o.getSymptoms(), n.getSymptoms());
            }
        });
        this.list = new ArrayList<>(newList);
        diff.dispatchUpdatesTo(this);
    }

    @NonNull
    @Override
    public VitalViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VitalViewHolder(ItemVitalBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VitalViewHolder holder, int position) {
        Vital item = list.get(position);
        ItemVitalBinding b = holder.binding;
        Context c = b.getRoot().getContext();
        VitalType type = VitalType.of(item.getType());

        String name = type != null ? c.getString(type.label == R.string.vitals_type_spo2
                ? R.string.vitals_type_spo2_long : type.label) : item.getType();
        b.tvTitle.setText(name);
        int hue = type != null ? type.hue : R.color.lumen_muted;
        int wash = type != null ? type.wash : R.color.lumen_paper_alt;
        b.imgIcon.setImageResource(type != null ? type.icon : R.drawable.ic_tb_activity);
        b.imgIcon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(c, hue)));
        b.imgIcon.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(c, wash)));

        String value = item.getValue2() != null && !item.getValue2().isEmpty()
                ? item.getValue1() + "/" + item.getValue2() : item.getValue1();
        b.tvValue.setText(value);
        b.tvUnit.setText(item.getUnit());

        String when = when(c, item.getTimestamp());
        String tags = VitalTags.label(c, item.getContextTags(), item.getSymptoms());
        b.tvDate.setText(tags.isEmpty() ? when : when + " · " + tags);
        b.getRoot().setContentDescription(c.getString(R.string.vitals_reading_desc, name, value, item.getUnit(),
                b.tvDate.getText()));
        b.getRoot().setOnClickListener(v -> onTapped.onTapped(item));
        // Swiping is not available to everyone: the same delete as a screen reader action.
        androidx.core.view.ViewCompat.removeAccessibilityAction(b.getRoot(), R.id.action_delete_reading);
        androidx.core.view.ViewCompat.replaceAccessibilityAction(b.getRoot(),
                new androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                        R.id.action_delete_reading, c.getString(R.string.vitals_delete)),
                null, (v, args) -> {
                    onDelete.onDelete(item);
                    return true;
                });
    }

    /** "Today, 10:00 AM", "Yesterday, 9:40 PM", "Mon, 7:30 AM" or "3 Dec, 7:30 AM". */
    static String when(Context c, long timestamp) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneId.systemDefault());
        String clock = t.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
        return switch (ReadingTime.day(t, LocalDateTime.now())) {
            case TODAY -> c.getString(R.string.vitals_today_at, clock);
            case YESTERDAY -> c.getString(R.string.vitals_yesterday_at, clock);
            case THIS_WEEK -> c.getString(R.string.vitals_day_at,
                    t.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())), clock);
            case EARLIER -> c.getString(R.string.vitals_day_at,
                    t.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())), clock);
        };
    }

    @Override
    public int getItemCount() {
        return list.size();
    }

    public static class VitalViewHolder extends RecyclerView.ViewHolder {
        final ItemVitalBinding binding;

        public VitalViewHolder(ItemVitalBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
