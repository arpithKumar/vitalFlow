package com.vitalflow.app.ui.meds;

import com.vitalflow.app.utils.Bidi;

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
import com.vitalflow.app.utils.MedSchedule;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Objects;

/**
 * Medications that are not due today: not due on this day (with their next date), not started yet (with
 * their start date), or ended (with Restart).
 */
public class InactiveMedsAdapter extends ListAdapter<Medication, InactiveMedsAdapter.Holder> {

    public enum Mode { NOT_TODAY, UPCOMING, ENDED }

    public interface Listener {
        void onRestart(Medication med);

        void onEdit(Medication med);
    }

    private final Mode mode;
    private final Listener listener;

    public InactiveMedsAdapter(Mode mode, Listener listener) {
        super(DIFF);
        this.mode = mode;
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
        android.content.Context c = b.getRoot().getContext();
        MedForm form = MedForm.of(med.getType());
        b.imgInactiveIcon.setImageResource(form.icon);
        b.imgInactiveIcon.setImageTintList(android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(c, form.hue)));
        b.imgInactiveIcon.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(c, form.wash)));
        String dosage = med.getDosage() == null ? "" : med.getDosage();
        if (mode == Mode.NOT_TODAY) {
            String repeats = RepeatSummary.of(b.getRoot().getContext(), med);
            b.tvInactiveDetail.setText(repeats == null ? dosage : dosage + " · " + repeats);
            b.btnRestart.setVisibility(View.GONE);
            LocalDate next = MedSchedule.nextDue(med, LocalDate.now());
            b.tvStartsBadge.setVisibility(next == null ? View.GONE : View.VISIBLE);
            if (next != null) {
                b.tvStartsBadge.setText(b.getRoot().getContext().getString(R.string.meds_next_on,
                        Bidi.wrap(next.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)))));
            }
        } else if (mode == Mode.ENDED) {
            b.tvInactiveDetail.setText(b.getRoot().getContext().getString(
                    R.string.meds_ended_on, dosage, Bidi.wrap(display(med.getEndDate()))));
            b.btnRestart.setVisibility(View.VISIBLE);
            b.tvStartsBadge.setVisibility(View.GONE);
            b.btnRestart.setOnClickListener(v -> listener.onRestart(med));
        } else {
            String time = firstDose(med);
            b.tvInactiveDetail.setText(time == null ? dosage : dosage + " · " + time);
            b.btnRestart.setVisibility(View.GONE);
            b.tvStartsBadge.setVisibility(View.VISIBLE);
            b.tvStartsBadge.setText(b.getRoot().getContext().getString(
                    R.string.meds_starts_on, Bidi.wrap(display(med.getStartDate()))));
        }
        b.cardInactive.setOnClickListener(v -> listener.onEdit(med));
    }

    /** The first dose's time in the phone's format, or null. */
    @androidx.annotation.Nullable
    private static String firstDose(Medication med) {
        java.util.List<Integer> doses = com.vitalflow.app.utils.DoseSchedule.forMedication(
                med.getDoseTimes(), med.getTime(), med.getFrequencyPerDay());
        return doses.isEmpty() ? null : com.vitalflow.app.utils.DoseSchedule.time(doses.get(0))
                .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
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
                    && Objects.equals(a.getEndDate(), b.getEndDate())
                    && Objects.equals(a.getSelectedDays(), b.getSelectedDays())
                    && Objects.equals(a.getRepeatRule(), b.getRepeatRule());
        }
    };
}
