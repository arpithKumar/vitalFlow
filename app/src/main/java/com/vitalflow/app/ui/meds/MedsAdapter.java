package com.vitalflow.app.ui.meds;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Medication;
import com.google.android.material.chip.Chip;
import com.vitalflow.app.databinding.ItemMedicationBinding;
import com.vitalflow.app.utils.DoseSchedule;
import com.vitalflow.app.utils.NotificationHelper;
import com.vitalflow.app.utils.RowDose;

import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;

public class MedsAdapter extends RecyclerView.Adapter<MedsAdapter.MedViewHolder> {

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT);

    private List<Medication> list = new ArrayList<>();
    private final OnMedClickListener listener;

    public interface OnMedClickListener {
        void onStatusChange(Medication med, String status);

        void onCardClick(Medication med);
    }

    public MedsAdapter(OnMedClickListener listener) {
        this.listener = listener;
    }

    /**
     * What each card showed when the list was last set. Compared against new data instead of the old
     * Medication objects, because the edit sheet changes those objects in place before the new data
     * arrives, which would make an edit look like no change.
     */
    private List<String> shownIds = new ArrayList<>();
    private List<String> shownContent = new ArrayList<>();

    // Database-Driven Update: Just replace the list
    /** The chosen part of the day ({@code DoseSchedule.MORNING} etc.), or null for All. */
    @Nullable
    private String partOfDay;

    public void updateList(List<Medication> newList, @Nullable String part) {
        boolean partChanged = !java.util.Objects.equals(partOfDay, part);
        partOfDay = part;
        updateList(newList);
        // Rows that stayed show another dose under the new filter.
        if (partChanged && !list.isEmpty()) notifyItemRangeChanged(0, list.size());
    }

    public void updateList(List<Medication> newList) {
        List<String> oldIds = shownIds;
        List<String> oldContent = shownContent;
        DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return oldIds.size();
            }

            @Override
            public int getNewListSize() {
                return newList.size();
            }

            @Override
            public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
                return oldIds.get(oldItemPosition).equals(newList.get(newItemPosition).getId());
            }

            @Override
            public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
                return oldContent.get(oldItemPosition).equals(shown(newList.get(newItemPosition)));
            }
        });

        this.list = new ArrayList<>(newList);
        shownIds = new ArrayList<>();
        shownContent = new ArrayList<>();
        for (Medication m : newList) {
            shownIds.add(m.getId());
            shownContent.add(shown(m));
        }
        diffResult.dispatchUpdatesTo(this);
    }

    /** Everything a card shows; any change to it must redraw the card. */
    private static String shown(Medication m) {
        return String.join("|", String.valueOf(m.getStatus()), String.valueOf(m.getPillsLeft()),
                String.valueOf(m.getTimesTakenToday()), String.valueOf(m.getFrequencyPerDay()),
                String.valueOf(m.getName()), String.valueOf(m.getDosage()), String.valueOf(m.getType()),
                String.valueOf(m.getTime()), String.valueOf(m.getDoseTimes()), String.valueOf(m.getStartDate()),
                String.valueOf(m.getEndDate()), String.valueOf(m.getSelectedDays()), String.valueOf(m.getRepeatRule()),
                String.valueOf(m.getDoctorName()),
                String.valueOf(m.getLastActionDate()));
    }

    public Medication getItem(int position) {
        if (position >= 0 && position < list.size()) {
            return list.get(position);
        }
        return null;
    }

    @NonNull
    @Override
    public MedViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemMedicationBinding binding = ItemMedicationBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new MedViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull MedViewHolder holder, int position) {
        Medication med = list.get(position);
        ItemMedicationBinding b = holder.binding;
        Context c = b.getRoot().getContext();
        MedForm form = MedForm.of(med.getType());

        b.imgIcon.setImageResource(form.icon);
        b.imgIcon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(c, form.hue)));
        b.imgIcon.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(c, form.wash)));

        b.tvMedName.setText(med.getName());
        showNextDose(b, c, med, partOfDay);
        String dosage = med.getDosage() == null ? "" : med.getDosage().trim();
        b.tvDosage.setText(dosage.isEmpty() ? c.getString(form.label)
                : c.getString(R.string.meds_dosage_form, dosage, c.getString(form.label)));

        // Doctor • repeats • dates
        StringBuilder extra = new StringBuilder();
        if (med.getDoctorName() != null && !med.getDoctorName().isEmpty()) extra.append(med.getDoctorName());
        String repeats = RepeatSummary.of(c, med);
        if (repeats != null) {
            if (extra.length() > 0) extra.append(" • ");
            extra.append(repeats);
        }
        if (med.getStartDate() != null && !med.getStartDate().isEmpty()) {
            if (extra.length() > 0) extra.append(" • ");
            extra.append(displayDate(med.getStartDate()));
            if (med.getEndDate() != null && !med.getEndDate().isEmpty()
                    && !med.getEndDate().equalsIgnoreCase(com.vitalflow.app.utils.MedSchedule.NO_END)) {
                extra.append(" – ").append(displayDate(med.getEndDate()));
            }
        }
        b.tvExtraInfo.setText(extra.toString());
        b.tvExtraInfo.setVisibility(extra.length() > 0 ? View.VISIBLE : View.GONE);

        // Every dose's time when there is more than one (the time above is the next one).
        List<Integer> doses = DoseSchedule.forMedication(med.getDoseTimes(), med.getTime(), med.getFrequencyPerDay());
        if (doses.size() > 1) {
            List<String> times = new ArrayList<>();
            for (int minutes : doses) times.add(DoseSchedule.time(minutes).format(CLOCK));
            b.tvDoseTimes.setText(String.join(" · ", times));
            b.tvDoseTimes.setVisibility(View.VISIBLE);
        } else {
            b.tvDoseTimes.setVisibility(View.GONE);
        }

        // Pills left; amber with a warning when running low. A cream isn't counted: no stock line.
        int left = med.getPillsLeft();
        b.tvRefill.setVisibility(form.counted() ? View.VISIBLE : View.GONE);
        if (form.counted()) {
            b.tvRefill.setText(c.getResources().getQuantityString(form.left, left, left));
            boolean low = MedForm.isLowStock(left);
            paint(b.tvRefill, low ? R.color.lumen_wash_amber : 0, low ? R.drawable.ic_tb_alert_circle : 0,
                    low ? R.color.lumen_hue_amber : 0);
        }

        if (med.getPrescriptionUri() != null && !med.getPrescriptionUri().isEmpty()) {
            b.btnViewPrescription.setVisibility(View.VISIBLE);
            b.btnViewPrescription.setOnClickListener(v -> showPrescription(v, med.getPrescriptionUri()));
        } else {
            b.btnViewPrescription.setVisibility(View.GONE);
        }

        showStatus(b, c, med.getStatus(), med.getTimesTakenToday(), med.getFrequencyPerDay());

        b.cardRoot.setOnClickListener(v -> listener.onCardClick(med));
        b.btnTake.setOnClickListener(v -> {
            listener.onStatusChange(med, "TAKEN");
            if (form.counted() && MedForm.isLowStock(med.getPillsLeft())) {
                NotificationHelper.sendLowStockAlert(v.getContext(), med.getName(), med.getPillsLeft());
            }
        });
        b.btnSkip.setOnClickListener(v -> listener.onStatusChange(med, "SKIPPED"));
        b.tvStatus.setOnClickListener(v -> listener.onStatusChange(med, "PENDING"));
    }

    /**
     * Today's state: Skip / Take while doses are due (with "1 of 2 taken" once some are taken),
     * or a Taken / Skipped capsule. Tapping a capsule undoes it.
     */
    private static void showStatus(ItemMedicationBinding b, Context c, String status, int taken, int total) {
        boolean done = "TAKEN".equals(status);
        boolean skipped = "SKIPPED".equals(status);
        boolean partial = !done && !skipped && total > 1 && taken > 0;
        b.btnSkip.setVisibility(done || skipped ? View.GONE : View.VISIBLE);
        b.btnTake.setVisibility(done || skipped ? View.GONE : View.VISIBLE);
        b.tvStatus.setVisibility(done || skipped || partial ? View.VISIBLE : View.GONE);
        if (done) {
            b.tvStatus.setText(R.string.meds_status_taken);
            paint(b.tvStatus, R.color.lumen_wash_green, R.drawable.ic_tb_check, R.color.lumen_hue_green);
        } else if (skipped) {
            b.tvStatus.setText(R.string.meds_status_skipped);
            paint(b.tvStatus, R.color.lumen_paper_alt, 0, 0);
        } else if (partial) {
            b.tvStatus.setText(c.getResources().getQuantityString(R.plurals.meds_status_partial, total, taken, total));
            paint(b.tvStatus, R.color.lumen_wash_violet, R.drawable.ic_tb_check, R.color.lumen_hue_violet);
        }
        b.tvStatus.setContentDescription(b.tvStatus.getText() + ". " + c.getString(R.string.meds_status_undo_hint));
    }

    /** A capsule filled with {@code wash} (0: outlined) and an optional tinted icon. */
    private static void paint(Chip chip, @ColorRes int wash, @DrawableRes int icon, @ColorRes int iconTint) {
        Context c = chip.getContext();
        chip.setChipBackgroundColor(ColorStateList.valueOf(wash == 0 ? Color.TRANSPARENT : ContextCompat.getColor(c, wash)));
        chip.setChipStrokeWidth(wash == 0 ? c.getResources().getDisplayMetrics().density : 0f);
        if (icon != 0) {
            chip.setChipIconResource(icon);
            chip.setChipIconTint(ColorStateList.valueOf(ContextCompat.getColor(c, iconTint)));
            chip.setChipIconVisible(true);
        } else {
            chip.setChipIconVisible(false);
        }
    }

    /** The prescription photo, full screen; a tap closes it. */
    private static void showPrescription(View v, String uri) {
        android.app.Dialog dialog = new android.app.Dialog(v.getContext(), android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        android.widget.ImageView image = new android.widget.ImageView(v.getContext());
        image.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription(v.getContext().getString(R.string.meds_view_prescription));
        try {
            image.setImageURI(android.net.Uri.parse(uri));
        } catch (SecurityException | IllegalArgumentException e) {
            android.widget.Toast.makeText(v.getContext(), R.string.meds_prescription_failed, android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        image.setOnClickListener(x -> dialog.dismiss());
        dialog.setContentView(image);
        dialog.show();
    }

    @Override
    public int getItemCount() {
        return list.size();
    }

    public static class MedViewHolder extends RecyclerView.ViewHolder {
        final ItemMedicationBinding binding;

        public MedViewHolder(ItemMedicationBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }

    /** Stored dates are ISO ("2026-12-31"); show them in the phone's format. */
    private static String displayDate(String stored) {
        java.time.LocalDate date = com.vitalflow.app.utils.DateKeys.parseDay(stored);
        return date == null ? stored
                : date.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM));
    }

    /**
     * The dose this row is about and its time; "Overdue · 8:00 AM" in the signal colour once that
     * dose's time has passed. Under a part of the day it is that part's dose ({@link RowDose}).
     */
    private static void showNextDose(ItemMedicationBinding b, Context c, Medication med, @Nullable String part) {
        java.util.List<Integer> doses = DoseSchedule.forMedication(
                med.getDoseTimes(), med.getTime(), med.getFrequencyPerDay());
        boolean today = com.vitalflow.app.utils.DateKeys.today().equals(med.getLastActionDate());
        int now = DoseSchedule.minutes(java.time.LocalTime.now());
        RowDose dose = RowDose.of(doses, today ? med.getTimesTakenToday() : 0, part, now);
        boolean skipped = today && "SKIPPED".equals(med.getDbStatus());
        boolean overdue = dose.overdue() && !skipped;
        String label = DoseSchedule.time(dose.minutes())
                .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT));
        b.tvTime.setText(overdue ? c.getString(R.string.home_overdue, label) : label);
        b.tvTime.setTextColor(ContextCompat.getColor(c, overdue ? R.color.lumen_signal_text : R.color.lumen_muted));
    }
}
