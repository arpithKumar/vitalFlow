package com.vitalflow.app.ui.meds;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.content.res.ColorStateList;
import java.time.format.FormatStyle;
import java.time.format.DateTimeFormatter;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.Instant;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.UiUtils;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.databinding.BottomSheetMedHistoryBinding;
import com.vitalflow.app.data.repository.MedicationRepository;

import java.util.List;
import java.util.Locale;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

@AndroidEntryPoint
public class MedHistoryBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_MED_ID = "med_id";
    private static final String ARG_MED_NAME = "med_name";

    @Inject
    MedicationRepository medications;

    private BottomSheetMedHistoryBinding binding;
    private final CompositeDisposable disposables = new CompositeDisposable();

    /**
     * Per-medication history.
     */
    public static MedHistoryBottomSheet newInstance(String medId, String medName) {
        MedHistoryBottomSheet sheet = new MedHistoryBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_MED_ID, medId);
        args.putString(ARG_MED_NAME, medName);
        sheet.setArguments(args);
        return sheet;
    }

    /**
     * Global history across all medications.
     */
    public static MedHistoryBottomSheet newInstanceAll() {
        return new MedHistoryBottomSheet();
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = BottomSheetMedHistoryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        String medId = getArguments() != null ? getArguments().getString(ARG_MED_ID) : null;
        String medName = getArguments() != null ? getArguments().getString(ARG_MED_NAME) : null;

        binding.tvHistoryTitle.setText(medId != null ? getString(R.string.history_title_one, medName)
                : getString(R.string.history_title_all));
        binding.btnCloseHistory.setOnClickListener(v -> dismiss());

        binding.rvHistory.setLayoutManager(new LinearLayoutManager(requireContext()));

        io.reactivex.rxjava3.core.Single<java.util.List<MedicationHistory>> query = medications.history(medId);

        disposables.add(
                query.subscribeOn(Schedulers.io())
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(this::showHistory, e -> AppLog.error("MedHistory", "History not loaded", e))
        );
    }

    @SuppressLint("NotifyDataSetChanged")
    private void showHistory(List<MedicationHistory> entries) {
        if (entries.isEmpty()) {
            binding.tvHistoryEmpty.setVisibility(View.VISIBLE);
            binding.rvHistory.setVisibility(View.GONE);
            return;
        }
        binding.tvHistoryEmpty.setVisibility(View.GONE);
        binding.rvHistory.setVisibility(View.VISIBLE);
        binding.rvHistory.setAdapter(new HistoryAdapter(entries, getArguments() == null || getArguments().getString(ARG_MED_ID) == null));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }

    // ---- Inner adapter ----

    private class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.VH> {

        private final List<MedicationHistory> items;
        /** Every medicine's history shows each dose's medicine; one medicine's doesn't need it. */
        private final boolean allMedicines;
        private final DateTimeFormatter clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT);
        private final DateTimeFormatter dayAndClock = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT);

        HistoryAdapter(List<MedicationHistory> items, boolean allMedicines) {
            this.items = items;
            this.allMedicines = allMedicines;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_med_history_row, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            MedicationHistory entry = items.get(position);
            boolean taken = "TAKEN".equalsIgnoreCase(entry.action);
            String action = getString(taken ? R.string.history_taken : R.string.history_skipped);
            h.tvAction.setText(allMedicines && entry.medName != null
                    ? getString(R.string.history_med_action, entry.medName, action.toLowerCase(Locale.getDefault()))
                    : action);
            h.tvTime.setText(when(entry.timestamp));
            h.ivIcon.setImageResource(taken ? R.drawable.ic_tb_check : R.drawable.ic_tb_x);
            h.ivIcon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(),
                    taken ? R.color.lumen_hue_green : R.color.lumen_hue_rose)));
            h.ivIcon.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(),
                    taken ? R.color.lumen_wash_green : R.color.lumen_wash_rose)));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        /** "Today, 8:02 AM", or the date and time, in the phone's own format. */
        private String when(long millis) {
            LocalDateTime at = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
            return at.toLocalDate().equals(LocalDate.now()) ? getString(R.string.history_today, at.format(clock))
                    : at.format(dayAndClock);
        }

        class VH extends RecyclerView.ViewHolder {
            final ImageView ivIcon;
            final TextView tvAction;
            final TextView tvTime;

            VH(View itemView) {
                super(itemView);
                ivIcon = itemView.findViewById(R.id.ivHistoryIcon);
                tvAction = itemView.findViewById(R.id.tvHistoryAction);
                tvTime = itemView.findViewById(R.id.tvHistoryTime);
            }
        }
    }
}
