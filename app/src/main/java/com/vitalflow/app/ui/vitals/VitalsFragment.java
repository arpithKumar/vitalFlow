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
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.fragment.NavHostFragment;
import androidx.core.widget.TextViewCompat;
import com.vitalflow.app.ui.lumen.AreaChartView;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.vitalflow.app.R;
import com.vitalflow.app.ui.lumen.Motion;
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
import java.time.format.FormatStyle;
import java.time.ZonedDateTime;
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

    @javax.inject.Inject
    com.vitalflow.app.data.people.PeopleRepository people;

    @javax.inject.Inject
    com.vitalflow.app.data.people.CurrentPerson currentPerson;

    /** Recent logs show this many until "Show all". */
    private static final int RECENT_SHOWN = 15;

    private FragmentVitalsBinding binding;
    private VitalsViewModel viewModel;
    private VitalsAdapter adapter;
    private List<Vital> vitals = new ArrayList<>();
    @Nullable private LatestIconMotion iconMotion;
    /** The reading to point at after the chart is redrawn (a tapped log), or null. */
    @Nullable private Vital pending;

    @Nullable
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.tab(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        viewModel = new ViewModelProvider(this).get(VitalsViewModel.class);
        binding = FragmentVitalsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        com.vitalflow.app.ui.people.WhoseBanner.bind(getViewLifecycleOwner(), binding.whose, people, currentPerson,
                com.vitalflow.app.R.string.whose_vitals, "Readings");
        StatusBarFit.apply(binding.getRoot(), binding.vitalsContent, binding.statusScrim, binding.vitalsScroll, binding.swipeRefresh);
        // The end of the page clears the system navigation too (three buttons need more room).
        UiUtils.clearNavigationBar(binding.vitalsContent);
        iconMotion = new LatestIconMotion(binding.imgLatestHR, binding.imgLatestBP, binding.imgLatestSpO2,
                binding.imgLatestWeight, binding.imgEmptyHeart);
        binding.btnBack.setOnClickListener(v -> Navigation.findNavController(view).popBackStack());

        adapter = new VitalsAdapter(this::showInChart, this::delete);
        binding.rvVitals.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvVitals.setAdapter(adapter);
        new ItemTouchHelper(new ReadingSwipe(requireContext(),
                p -> p < adapter.getItemCount() ? adapter.item(p) : null, this::delete)).attachToRecyclerView(binding.rvVitals);
        // Every reading opens on its own screen (one recycling list), so hundreds open at once.
        binding.btnShowAll.setOnClickListener(v -> NavHostFragment.findNavController(this)
                .navigate(R.id.action_vitals_to_allReadings));

        for (VitalType t : VitalType.values()) ChoiceChips.tint(chip(t), t.wash);
        // Weight is a focus area and Heart & BP isn't: the chart opens on weight.
        com.vitalflow.app.data.account.FocusChoice focus = com.vitalflow.app.data.account.FocusAreas.read(requireContext());
        if (savedInstanceState == null && focus.has(com.vitalflow.app.data.account.FocusChoice.WEIGHT)
                && !focus.has(com.vitalflow.app.data.account.FocusChoice.HEART)) {
            chip(VitalType.WEIGHT).setChecked(true);
        }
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
            showChosenReading();
        });
        // A reading tapped in All readings: show it on the chart.
        NavBackStackEntry here = NavHostFragment.findNavController(this).getCurrentBackStackEntry();
        if (here != null) {
            here.getSavedStateHandle().<String>getLiveData(AllReadingsFragment.RESULT_SHOW)
                    .observe(getViewLifecycleOwner(), id -> showChosenReading());
        }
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
        binding.rowChartKey.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) {
            binding.tvChartEmpty.setText(getString(R.string.vitals_chart_empty, getString(type.inSentence)));
            pending = null;
            return;
        }

        // Several readings a day: one mark per day (its lowest to highest, and its average).
        ZoneId zone = ZoneId.systemDefault();
        boolean perDay = series.perDay(zone);
        List<VitalSeries.Day> days = perDay ? series.days(zone) : null;
        int n = perDay ? days.size() : points.size();
        long[] times = new long[n];
        float[] values = new float[n];
        float[] lows = perDay ? new float[n] : null, highs = perDay ? new float[n] : null;
        for (int i = 0; i < n; i++) {
            if (perDay) {
                VitalSeries.Day d = days.get(i);
                times[i] = d.time();
                values[i] = d.average();
                lows[i] = d.min();
                highs[i] = d.max();
            } else {
                times[i] = points.get(i).time();
                values[i] = points.get(i).value();
            }
        }
        DateTimeFormatter day = DateTimeFormatter.ofPattern("EEE d", Locale.getDefault());
        DateTimeFormatter clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT);
        boolean week = times[n - 1] - times[0] <= 7L * 86_400_000L;
        DateTimeFormatter axis = DateTimeFormatter.ofPattern(week ? "EEE" : "d MMM", Locale.getDefault());
        AreaChartView.Label label = perDay
                ? i -> {
                    VitalSeries.Day d = days.get(i);
                    return getString(R.string.vitals_day_point, d.date().format(day), number(type, d.average()),
                            number(type, d.min()), number(type, d.max()),
                            getResources().getQuantityString(R.plurals.vitals_readings, d.count(), d.count()));
                }
                : i -> {
                    ZonedDateTime t = Instant.ofEpochMilli(points.get(i).time()).atZone(zone);
                    return getString(R.string.vitals_point, shown(points.get(i).source()), type.unit,
                            t.format(day), t.format(clock));
                };
        binding.chartVitals.setColor(ContextCompat.getColor(c, type.hue));
        binding.chartVitals.setData(times, values, lows, highs, type.bandLow, type.bandHigh, label,
                t -> Instant.ofEpochMilli(t).atZone(zone).format(axis));
        showKey(type, perDay);

        String avg = number(type, series.average()), min = number(type, series.min()), max = number(type, series.max());
        binding.tvAvg.setText(getString(R.string.vitals_avg, avg));
        binding.tvMin.setText(getString(R.string.vitals_min, min));
        binding.tvMax.setText(getString(R.string.vitals_max, max, type.unit));
        binding.chartVitals.setContentDescription(getResources().getQuantityString(R.plurals.vitals_chart_desc, points.size(), name, points.size(),
                avg, type.unit, min, max));

        if (pending != null) {
            if (perDay) {
                binding.chartVitals.select(VitalSeries.dayOf(days, pending));
            } else {
                for (int i = 0; i < points.size(); i++) {
                    if (points.get(i).source() == pending) binding.chartVitals.select(i);
                }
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
    /** The key under the chart: what the line, the day bars and the green band mean. */
    private void showKey(VitalType type, boolean perDay) {
        Context c = requireContext();
        ColorStateList hue = ColorStateList.valueOf(ContextCompat.getColor(c, type.hue));
        binding.keyPoint.setText(perDay ? R.string.vitals_key_average : R.string.vitals_key_reading);
        TextViewCompat.setCompoundDrawableTintList(binding.keyPoint, hue);
        binding.keyRange.setVisibility(perDay ? View.VISIBLE : View.GONE);
        TextViewCompat.setCompoundDrawableTintList(binding.keyRange,
                ColorStateList.valueOf(androidx.core.graphics.ColorUtils.setAlphaComponent(ContextCompat.getColor(c, type.hue), 70)));
        binding.keyBand.setVisibility(type.hasBand() ? View.VISIBLE : View.GONE);
        if (type.hasBand()) {
            binding.keyBand.setText(getString(R.string.vitals_key_band, number(type, type.bandLow),
                    number(type, type.bandHigh), type.unit));
        }
    }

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

    /** The reading handed back by All readings, once the readings have loaded; shown once. */
    private void showChosenReading() {
        NavBackStackEntry here = NavHostFragment.findNavController(this).getCurrentBackStackEntry();
        if (here == null || vitals.isEmpty()) return;
        String id = here.getSavedStateHandle().get(AllReadingsFragment.RESULT_SHOW);
        if (id == null) return;
        here.getSavedStateHandle().remove(AllReadingsFragment.RESULT_SHOW);
        for (Vital v : vitals) {
            if (id.equals(v.getId())) {
                showInChart(v);
                binding.vitalsScroll.post(this::scrollToChart);
                return;
            }
        }
    }

    /** Scrolls the page so the chart's section is in view (its title just under the status bar). */
    private void scrollToChart() {
        if (binding == null) return;
        int y = 0;
        View v = binding.chipGroupVitalType;
        while (v != null && v != binding.vitalsScroll) {
            y += v.getTop();
            v = v.getParent() instanceof View p ? p : null;
        }
        float dp = getResources().getDisplayMetrics().density;
        binding.vitalsScroll.smoothScrollTo(0, Math.max(0, y - Math.round(96 * dp)));
    }

    // --- Recent logs ---

    private void showRecent() {
        boolean empty = vitals.isEmpty();
        binding.layoutEmptyVitals.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.rvVitals.setVisibility(empty ? View.GONE : View.VISIBLE);
        boolean more = vitals.size() > RECENT_SHOWN;
        binding.btnShowAll.setVisibility(more ? View.VISIBLE : View.GONE);
        binding.btnShowAll.setText(getResources().getQuantityString(R.plurals.vitals_show_all, vitals.size(), vitals.size()));
        adapter.updateData(more ? vitals.subList(0, RECENT_SHOWN) : vitals);
    }

    /** Deletes a reading (here, the backup and other phones), with Undo. */
    private void delete(Vital vital) {
        ReadingDelete.run(viewModel, binding.getRoot(), vital);
    }

    /** Swipe a reading left to delete it: a rose wash with a bin shows behind it. */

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
        sheet.setListener(vital -> viewModel.addVital(vital));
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
        // Fades out to show the content (no blink); instant with animations off.
        View skeleton = binding.shimmerVitalsContainer;
        if (skeleton.getVisibility() == View.VISIBLE) {
            skeleton.animate().alpha(0f).setDuration(com.vitalflow.app.ui.lumen.Motion.MICRO)
                    .withEndAction(() -> {
                        skeleton.setVisibility(View.GONE);
                        skeleton.setAlpha(1f);
                    }).start();
        }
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
