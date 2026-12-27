package com.vitalflow.app.ui.period;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.vitalflow.app.R;
import com.vitalflow.app.databinding.ItemCycleHistoryBinding;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Past periods: dates, days of bleeding and cycle length. */
final class CycleHistoryAdapter extends RecyclerView.Adapter<CycleHistoryAdapter.Holder> {

    private List<CyclePrediction.Cycle> data = new ArrayList<>();

    void setData(List<CyclePrediction.Cycle> cycles) {
        List<CyclePrediction.Cycle> old = data;
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return old.size();
            }

            @Override
            public int getNewListSize() {
                return cycles.size();
            }

            @Override
            public boolean areItemsTheSame(int o, int n) {
                return old.get(o).start().equals(cycles.get(n).start());
            }

            @Override
            public boolean areContentsTheSame(int o, int n) {
                // A row also shows the next cycle's start, through its length.
                return old.get(o).equals(cycles.get(n))
                        && CycleLengths.lengthOf(old, o) == CycleLengths.lengthOf(cycles, n);
            }
        });
        data = new ArrayList<>(cycles);
        diff.dispatchUpdatesTo(this);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemCycleHistoryBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        CyclePrediction.Cycle c = data.get(position);
        Context ctx = holder.itemView.getContext();
        DateTimeFormatter day = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault());
        String range = ctx.getString(R.string.cycle_previous_range, c.start().format(day), c.end().format(day));
        int days = CycleLengths.lengthOf(data, position);
        String length = days > 0 ? String.valueOf(days) : ctx.getString(R.string.cycle_stat_none);
        holder.binding.tvDateRange.setText(range);
        holder.binding.tvYear.setText(String.valueOf(c.start().getYear()));
        holder.binding.tvDuration.setText(String.valueOf(c.durationDays()));
        holder.binding.tvCycleLength.setText(length);
        // Read as one row: "Oct 14 – Oct 18 2026, 5 Days, 28 Cycle"
        holder.binding.rowCycle.setContentDescription(range + " " + c.start().getYear() + ", "
                + c.durationDays() + " " + ctx.getString(R.string.cycle_previous_days) + ", "
                + length + " " + ctx.getString(R.string.cycle_previous_length));
    }

    @Override
    public int getItemCount() {
        return data.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final ItemCycleHistoryBinding binding;

        Holder(ItemCycleHistoryBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
