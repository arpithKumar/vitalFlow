package com.vitalflow.app.ui.vitals;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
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
        Context c = holder.binding.getRoot().getContext();
        VitalRow.bind(holder.binding, item, when(c, item.getTimestamp()), onTapped::onTapped, onDelete::onDelete);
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
