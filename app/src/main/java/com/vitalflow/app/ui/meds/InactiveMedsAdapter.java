package com.vitalflow.app.ui.meds;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.databinding.ItemMedInactiveBinding;
import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Objects;

/** Medications that have ended (with Restart) or not started yet (with their start date). */
public class InactiveMedsAdapter extends ListAdapter<Medication, InactiveMedsAdapter.Holder> {

    public interface Listener {
        void onRestart(Medication med);

        void onEdit(Medication med);
    }

    private final boolean ended;
    private final Listener listener;

    /** @param ended true for the Ended group, false for Upcoming */
    public InactiveMedsAdapter(boolean ended, Listener listener) {
        super(DIFF);
        this.ended = ended;
        this.listener = listener;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemMedInactiveBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Medication med = getItem(position);
        ItemMedInactiveBinding b = holder.binding;
        b.tvInactiveName.setText(med.getName());
        String dosage = med.getDosage() == null ? "" : med.getDosage();
        if (ended) {
            b.tvInactiveDetail.setText(b.getRoot().getContext().getString(
                    R.string.meds_ended_on, dosage, display(med.getEndDate())));
            b.btnRestart.setVisibility(View.VISIBLE);
            b.tvStartsBadge.setVisibility(View.GONE);
            b.btnRestart.setOnClickListener(v -> listener.onRestart(med));
        } else {
            b.tvInactiveDetail.setText(med.getTime() == null ? dosage : dosage + " · " + med.getTime());
            b.btnRestart.setVisibility(View.GONE);
            b.tvStartsBadge.setVisibility(View.VISIBLE);
            b.tvStartsBadge.setText(b.getRoot().getContext().getString(
                    R.string.meds_starts_on, display(med.getStartDate())));
        }
        b.cardInactive.setOnClickListener(v -> listener.onEdit(med));
    }

    private static String display(String stored) {
        LocalDate date = DateKeys.parseDay(stored);
        return date == null ? String.valueOf(stored) : date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM));
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemMedInactiveBinding binding;

        Holder(ItemMedInactiveBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }

    private static final DiffUtil.ItemCallback<Medication> DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull Medication a, @NonNull Medication b) {
            return a.getId().equals(b.getId());
        }

        @Override
        public boolean areContentsTheSame(@NonNull Medication a, @NonNull Medication b) {
            return Objects.equals(a.getName(), b.getName()) && Objects.equals(a.getDosage(), b.getDosage())
                    && Objects.equals(a.getTime(), b.getTime()) && Objects.equals(a.getStartDate(), b.getStartDate())
                    && Objects.equals(a.getEndDate(), b.getEndDate());
        }
    };
}
