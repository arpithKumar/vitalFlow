package com.vitalflow.app.ui.vitals;

import com.vitalflow.app.ui.lumen.ChoiceChips;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.databinding.FragmentVitalsBinding;
import com.vitalflow.app.ui.lumen.StatusBarFit;
import com.vitalflow.app.ui.main.DockActions;
import com.vitalflow.app.utils.ConnectionNotice;
import com.vitalflow.app.utils.UiUtils;
import com.vitalflow.app.workers.HealthSyncWorker;
import com.vitalflow.app.workers.SyncWorker;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Vitals: the latest heart rate, blood pressure and oxygen; the trend of one type over a range
 * with its average, minimum and maximum; a note on the latest reading; and recent logs. Tapping a
 * latest reading or a log shows it in the chart.
 */
@AndroidEntryPoint
public class VitalsFragment extends Fragment implements DockActions {

    /** Recent logs show this many until "Show all". */
    private static final int RECENT_SHOWN = 15;

    private FragmentVitalsBinding binding;
    private VitalsViewModel viewModel;
    private VitalsAdapter adapter;
    private List<Vital> vitals = new ArrayList<>();
    private boolean showAll;
    @Nullable private LatestIconMotion iconMotion;
    /** The reading to point at after the chart is redrawn (a tapped log), or null. */
    @Nullable private Vital pending;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        viewModel = new ViewModelProvider(this).get(VitalsViewModel.class);
        binding = FragmentVitalsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        StatusBarFit.apply(binding.getRoot(), binding.vitalsContent, binding.statusScrim, binding.vitalsScroll, binding.swipeRefresh);
        iconMotion = new LatestIconMotion(binding.imgLatestHR, binding.imgLatestBP, binding.imgLatestSpO2,
                binding.imgLatestWeight, binding.imgEmptyHeart);
        binding.btnBack.setOnClickListener(v -> Navigation.findNavController(view).popBackStack());

        adapter = new VitalsAdapter(this::showInChart, this::delete);
        binding.rvVitals.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvVitals.setAdapter(adapter);
        new ItemTouchHelper(new SwipeToDelete()).attachToRecyclerView(binding.rvVitals);
        binding.btnShowAll.setOnClickListener(v -> {
            showAll = !showAll;
            showRecent();
        });

        for (VitalType t : VitalType.values()) ChoiceChips.tint(chip(t), t.wash);
        binding.chipGroupVitalType.setOnCheckedStateChangeListener((group, ids) -> showChart());
        binding.rangeGroup.addOnButtonCheckedListener((group, id, checked) -> {
            if (checked) showChart();
        });
        binding.latestHeartRate.setOnClickListener(v -> chooseType(VitalType.HEART_RATE, true));
        binding.latestBloodPressure.setOnClickListener(v -> chooseType(VitalType.BLOOD_PRESSURE, true));
        binding.latestSpO2.setOnClickListener(v -> chooseType(VitalType.SPO2, true));
        binding.latestWeight.setOnClickListener(v -> chooseType(VitalType.WEIGHT, true));
        for (VitalType t : VitalType.values()) {
            latestView(t).setContentDescription(getString(R.string.vitals_show_type, getString(t.label)));
        }
        binding.chartVitals.setOnPointSelected(index -> { /* the bubble shows the reading */ });

        startShimmer();
        viewModel.getAllVitals().observe(getViewLifecycleOwner(), list -> {
            stopShimmer();
            vitals = list != null ? list : new ArrayList<>();
            showLatest();
            showChart();
            showInsight();
            showRecent();
        });
        setupPullToRefresh();
    }

    // --- Latest readings ---

    private void showLatest() {
        String none = getString(R.string.vitals_latest_none);
        Vital hr = latest(VitalType.HEART_RATE), bp = latest(VitalType.BLOOD_PRESSURE), o2 = latest(VitalType.SPO2),
                kg = latest(VitalType.WEIGHT);
        binding.tvLatestHR.setText(hr != null ? hr.getValue1() : none);
        binding.tvLatestBP.setText(bp != null ? bp.getValue1() + "/" + bp.getValue2() : none);
        binding.tvLatestSpO2.setText(o2 != null ? o2.getValue1() : none);
        binding.tvLatestWeight.setText(kg != null ? kg.getValue1() : none);
    }

    @Nullable
    private Vital latest(VitalType type) {
        for (Vital v : vitals) if (type.stored.equals(v.getType())) return v; // newest first
        return null;
    }

    private View latestView(VitalType t) {
        return switch (t) {
            case HEART_RATE -> binding.latestHeartRate;
            case BLOOD_PRESSURE -> binding.latestBloodPressure;
            case SPO2 -> binding.latestSpO2;
            case WEIGHT -> binding.latestWeight;
        };
    }

    // --- Trend chart ---

    private Chip chip(VitalType t) {
        return switch (t) {
            case HEART_RATE -> binding.chipVitalHR;
            case BLOOD_PRESSURE -> binding.chipVitalBP;
            case SPO2 -> binding.chipVitalSpO2;
            case WEIGHT -> binding.chipVitalWeight;
        };
    }

    private VitalType chosenType() {
        int id = binding.chipGroupVitalType.getCheckedChipId();
        for (VitalType t : VitalType.values()) if (chip(t).getId() == id) return t;
        return VitalType.HEART_RATE;
    }

    private void chooseType(VitalType type, boolean scroll) {
        if (chosenType() != type) chip(type).setChecked(true); // redraws through the listener
        else showChart();
        if (scroll) binding.vitalsScroll.smoothScrollTo(0, binding.tvTrendTitle.getTop() - binding.tvTrendTitle.getHeight());
    }

    private long since() {
        return VitalRange.ofButton(binding.rangeGroup.getCheckedButtonId()).since(System.currentTimeMillis());
    }

    private void showChart() {
        if (binding == null) return;
        Context c = requireContext();
        VitalType type = chosenType();
        String name = getString(type.label);
        binding.tvTrendTitle.setText(getString(R.string.vitals_trends, name));
        int wash = ContextCompat.getColor(c, type.wash);
        ColorStateList segment = new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{wash, android.graphics.Color.TRANSPARENT});
        for (int i = 0; i < binding.rangeGroup.getChildCount(); i++) {
            ((MaterialButton) binding.rangeGroup.getChildAt(i)).setBackgroundTintList(segment);
        }

        VitalSeries series = VitalSeries.of(vitals, type, since());
        List<VitalSeries.Point> points = series.points();
        boolean empty = points.isEmpty();
        binding.chartVitals.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.rowSummary.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.tvChartEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            binding.tvChartEmpty.setText(getString(R.string.vitals_chart_empty, getString(type.inSentence)));
            pending = null;
            return;
        }

        long[] times = new long[points.size()];
        float[] values = new float[points.size()];
        for (int i = 0; i < points.size(); i++) {
            times[i] = points.get(i).time();
            values[i] = points.get(i).value();
        }
        DateTimeFormatter day = DateTimeFormatter.ofPattern("EEE d", Locale.getDefault());
        binding.chartVitals.setColor(ContextCompat.getColor(c, type.hue));
        binding.chartVitals.setData(times, values, type.bandLow, type.bandHigh,
                type.hasBand() ? getString(R.string.vitals_normal_range) : null,
                i -> getString(R.string.vitals_point, shown(points.get(i).source()),
                        Instant.ofEpochMilli(points.get(i).time()).atZone(ZoneId.systemDefault()).format(day)));

        String avg = number(type, series.average()), min = number(type, series.min()), max = number(type, series.max());
        binding.tvAvg.setText(getString(R.string.vitals_avg, avg));
        binding.tvMin.setText(getString(R.string.vitals_min, min));
        binding.tvMax.setText(getString(R.string.vitals_max, max, type.unit));
        binding.chartVitals.setContentDescription(getResources().getQuantityString(R.plurals.vitals_chart_desc, points.size(), name, points.size(),
                avg, type.unit, min, max));

        if (pending != null) {
            for (int i = 0; i < points.size(); i++) {
                if (points.get(i).source() == pending) binding.chartVitals.select(i);
            }
            pending = null;
        }
    }

    /** A tapped log: its type, a range that includes it, and the chart pointing at it. */
    private void showInChart(Vital vital) {
        VitalType type = VitalType.of(vital.getType());
        if (type == null) return;
        @IdRes int range = VitalRange.toShow(vital.getTimestamp(), System.currentTimeMillis()).button;
        pending = vital;
        if (binding.rangeGroup.getCheckedButtonId() != range) binding.rangeGroup.check(range); // redraws
        chooseType(type, true);
    }

    /** "118/76" for blood pressure, otherwise the value as saved. */
    private static String shown(Vital v) {
        return v.getValue2() != null && !v.getValue2().isEmpty() ? v.getValue1() + "/" + v.getValue2() : v.getValue1();
    }

    /** Whole numbers, except weight with one decimal. */
    private static String number(VitalType type, float value) {
        BigDecimal d = BigDecimal.valueOf(value).setScale(type == VitalType.WEIGHT ? 1 : 0, RoundingMode.HALF_UP);
        return d.stripTrailingZeros().toPlainString();
    }

    // --- Note on the latest reading ---

    private void showInsight() {
        VitalInsight insight = VitalInsight.of(vitals.isEmpty() ? null : vitals.get(0));
        if (insight == null) {
            binding.cardInsight.setVisibility(View.GONE);
            return;
        }
        Context c = requireContext();
        boolean tip = insight.kind() == VitalInsight.Kind.TIP;
        binding.cardInsight.setVisibility(View.VISIBLE);
        binding.cardInsight.setBackgroundTintList(ColorStateList.valueOf(
                ContextCompat.getColor(c, tip ? R.color.lumen_wash_blue : R.color.lumen_wash_rose)));
        binding.imgInsight.setImageResource(tip ? R.drawable.ic_tb_bulb : R.drawable.ic_tb_alert_circle);
        binding.imgInsight.setImageTintList(ColorStateList.valueOf(
                ContextCompat.getColor(c, tip ? R.color.lumen_hue_blue : R.color.lumen_hue_rose)));
        binding.tvInsightTitle.setText(tip ? R.string.vitals_did_you_know : R.string.vitals_about_reading);
        binding.tvInsightText.setText(switch (insight.message()) {
            case HR_SLEEP_TIP -> getString(R.string.vitals_insight_hr_sleep);
            case HR_HIGH -> getString(R.string.vitals_insight_hr_high, insight.value());
            case HR_HIGH_MISSED_MEDS -> getString(R.string.vitals_insight_hr_high_missed, insight.value());
            case SPO2_LOW -> getString(R.string.vitals_insight_spo2_low, insight.value());
            case SPO2_VERY_LOW -> getString(R.string.vitals_insight_spo2_very_low, insight.value());
        });
    }

    // --- Recent logs ---

    private void showRecent() {
        boolean empty = vitals.isEmpty();
        binding.layoutEmptyVitals.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.rvVitals.setVisibility(empty ? View.GONE : View.VISIBLE);
        boolean more = vitals.size() > RECENT_SHOWN;
        binding.btnShowAll.setVisibility(more ? View.VISIBLE : View.GONE);
        binding.btnShowAll.setText(showAll ? getString(R.string.vitals_show_fewer)
                : getString(R.string.vitals_show_all, vitals.size()));
        adapter.updateData(showAll || !more ? vitals : vitals.subList(0, RECENT_SHOWN));
    }

    /** Deletes a reading (here, the backup and other phones), with Undo. */
    private void delete(Vital vital) {
        viewModel.deleteVital(vital, () -> {
            if (binding == null) return;
            Context c = requireContext();
            UiUtils.showCustomSnackbar(binding.getRoot(), c, getString(R.string.vitals_deleted),
                    ContextCompat.getColor(c, R.color.lumen_ink), ContextCompat.getColor(c, R.color.lumen_signal),
                    R.drawable.ic_tb_trash, null, v -> viewModel.insertVital(vital));
        });
    }

    /** Swipe a reading left to delete it: a rose wash with a bin shows behind it. */
    private final class SwipeToDelete extends ItemTouchHelper.SimpleCallback {
        private final Paint wash = new Paint();
        @Nullable private final Drawable bin;

        SwipeToDelete() {
            super(0, ItemTouchHelper.LEFT);
            Context c = requireContext();
            wash.setColor(ContextCompat.getColor(c, R.color.lumen_wash_rose));
            bin = ContextCompat.getDrawable(c, R.drawable.ic_tb_trash);
            if (bin != null) bin.setTint(ContextCompat.getColor(c, R.color.lumen_hue_rose));
        }

        @Override
        public boolean onMove(@NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder v, @NonNull RecyclerView.ViewHolder t) {
            return false;
        }

        @Override
        public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {
            int position = holder.getBindingAdapterPosition();
            if (position == RecyclerView.NO_POSITION || position >= adapter.getItemCount()) return;
            delete(adapter.item(position));
        }

        @Override
        public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder holder,
                                float dX, float dY, int state, boolean active) {
            if (state == ItemTouchHelper.ACTION_STATE_SWIPE && dX < 0) {
                View item = holder.itemView;
                c.drawRect(item.getRight() + dX, item.getTop(), item.getRight(), item.getBottom(), wash);
                if (bin != null) {
                    int size = Math.round(22 * item.getResources().getDisplayMetrics().density);
                    int top = item.getTop() + (item.getHeight() - size) / 2;
                    int right = item.getRight() - size;
                    if (right - size > item.getRight() + dX) {
                        bin.setBounds(right - size, top, right, top + size);
                        bin.draw(c);
                    }
                }
            }
            super.onChildDraw(c, r, holder, dX, dY, state, active);
        }
    }

    // --- Refresh, dock, loading ---

    private void setupPullToRefresh() {
        binding.swipeRefresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.lumen_action));
        binding.swipeRefresh.setOnRefreshListener(() -> {
            ConnectionNotice.internetNeeded();
            WorkManager.getInstance(requireContext()).enqueue(new OneTimeWorkRequest.Builder(SyncWorker.class).build());
            HealthSyncWorker.schedule(requireContext());
            // Room's live query refreshes the screen; the spinner only stops.
            binding.swipeRefresh.postDelayed(() -> {
                if (binding != null) binding.swipeRefresh.setRefreshing(false);
            }, 1500);
        });
    }

    /** Dock: "Log vitals". */
    @Override
    public void onDockPrimary() {
        if (binding == null) return;
        AddVitalBottomSheet sheet = new AddVitalBottomSheet();
        sheet.setListener(vital -> viewModel.insertVital(vital));
        sheet.show(getParentFragmentManager(), "AddVitalSheet");
    }

    private void startShimmer() {
        binding.shimmerVitalsContainer.setVisibility(View.VISIBLE);
        for (int i = 0; i < binding.shimmerVitalsContainer.getChildCount(); i++) {
            View child = binding.shimmerVitalsContainer.getChildAt(i);
            if (child instanceof com.facebook.shimmer.ShimmerFrameLayout) {
                ((com.facebook.shimmer.ShimmerFrameLayout) child).startShimmer();
            }
        }
    }

    private void stopShimmer() {
        if (binding == null) return;
        for (int i = 0; i < binding.shimmerVitalsContainer.getChildCount(); i++) {
            View child = binding.shimmerVitalsContainer.getChildAt(i);
            if (child instanceof com.facebook.shimmer.ShimmerFrameLayout) {
                ((com.facebook.shimmer.ShimmerFrameLayout) child).stopShimmer();
            }
        }
        binding.shimmerVitalsContainer.setVisibility(View.GONE);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (iconMotion != null) iconMotion.start();
    }

    @Override
    public void onPause() {
        if (iconMotion != null) iconMotion.stop();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (iconMotion != null) iconMotion.stop();
        iconMotion = null;
        binding = null;
    }
}
