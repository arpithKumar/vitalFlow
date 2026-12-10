package com.vitalflow.app.ui.vitals;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.chip.Chip;
import com.vitalflow.app.R;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.databinding.FragmentAllReadingsBinding;
import com.vitalflow.app.ui.lumen.ChoiceChips;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Every reading, newest first, under a heading per day, with type filters
 * (docs/design/lumen-v5-all-readings.html). One recycling list, so hundreds of readings open at
 * once (growing Vitals' own list in place froze the screen). Tap a reading to see it on Vitals'
 * chart; swipe left to delete it, with Undo.
 */
@AndroidEntryPoint
public class AllReadingsFragment extends Fragment {

    /** The id of the reading to show on Vitals' chart, handed back when one is tapped. */
    static final String RESULT_SHOW = "all_readings_show";

    @Nullable private FragmentAllReadingsBinding binding;
    private VitalsViewModel viewModel;
    private AllReadingsAdapter adapter;
    private List<Vital> readings = new ArrayList<>();
    @Nullable private String type; // null = every type

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.drillDown(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentAllReadingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        viewModel = new ViewModelProvider(this).get(VitalsViewModel.class);
        fitStatusBar();
        binding.btnBack.setOnClickListener(v -> requireActivity().getOnBackPressedDispatcher().onBackPressed());

        adapter = new AllReadingsAdapter(this::showOnVitals,
                v -> ReadingDelete.run(viewModel, requireView(), v));
        binding.rvAllReadings.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvAllReadings.setAdapter(adapter);
        new ItemTouchHelper(new ReadingSwipe(requireContext(), adapter::readingAt,
                v -> ReadingDelete.run(viewModel, requireView(), v))).attachToRecyclerView(binding.rvAllReadings);

        tint(binding.chipAll, R.color.lumen_wash_rose);
        for (VitalType t : VitalType.values()) tint(chip(t), t.wash);
        binding.chipGroupFilter.setOnCheckedStateChangeListener((group, ids) -> {
            type = null;
            for (VitalType t : VitalType.values()) {
                if (chip(t).isChecked()) type = t.stored;
            }
            show();
            binding.rvAllReadings.scrollToPosition(0);
        });

        viewModel.getAllVitals().observe(getViewLifecycleOwner(), list -> {
            readings = list != null ? list : new ArrayList<>();
            show();
        });
    }

    private void show() {
        if (binding == null) return;
        List<ReadingDays.Row> rows = ReadingDays.rows(readings, type, ZoneId.systemDefault());
        int count = 0;
        for (ReadingDays.Row r : rows) if (!r.isHeading()) count++;
        binding.tvAllCount.setText(count == 0 ? getString(R.string.all_readings_count_none)
                : getResources().getQuantityString(R.plurals.all_readings_count, count, count));
        binding.tvAllEmpty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        binding.rvAllReadings.setVisibility(rows.isEmpty() ? View.GONE : View.VISIBLE);
        adapter.submitList(rows);
    }

    /** Back to Vitals, which shows this reading on its chart. */
    private void showOnVitals(Vital vital) {
        NavController nav = NavHostFragment.findNavController(this);
        NavBackStackEntry vitals = nav.getPreviousBackStackEntry();
        if (vitals != null) vitals.getSavedStateHandle().set(RESULT_SHOW, vital.getId());
        nav.popBackStack();
    }

    private Chip chip(VitalType t) {
        return switch (t) {
            case HEART_RATE -> binding.chipHR;
            case BLOOD_PRESSURE -> binding.chipBP;
            case SPO2 -> binding.chipSpO2;
            case WEIGHT -> binding.chipWeight;
        };
    }

    private static void tint(Chip chip, int wash) {
        ChoiceChips.tint(chip, wash);
    }

    /** The header sits below the status bar; the list ends above the gesture bar. */
    private void fitStatusBar() {
        View content = binding.allReadingsContent;
        int top = content.getPaddingTop();
        View list = binding.rvAllReadings;
        int bottom = list.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            content.setPadding(content.getPaddingLeft(), top + insets.getInsets(WindowInsetsCompat.Type.statusBars()).top,
                    content.getPaddingRight(), content.getPaddingBottom());
            list.setPadding(list.getPaddingLeft(), list.getPaddingTop(), list.getPaddingRight(),
                    bottom + insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom);
            return insets;
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
