package com.vitalflow.app.ui.fitness;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.data.fitness.CustomExercise;
import com.vitalflow.app.data.fitness.FitnessRepository;
import com.vitalflow.app.data.fitness.FitnessSettings;
import com.vitalflow.app.data.fitness.OneRepMax;
import com.vitalflow.app.data.fitness.ProgressSeries;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.data.fitness.WorkoutSet;
import com.vitalflow.app.data.repository.VitalsRepository;
import com.vitalflow.app.databinding.FragmentExerciseProgressBinding;
import com.vitalflow.app.databinding.ItemFitnessBestBinding;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.ui.main.TabSwitcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * One exercise over time: the best set, the change over the range, the heaviest set each session
 * (gold = new best), an estimated 1-rep max, body weight from Vitals and every session (opens it).
 */
@AndroidEntryPoint
public class ExerciseProgressFragment extends Fragment {

    private static final long DAY = 86_400_000L;

    @Inject FitnessRepository fitness;
    @Inject FitnessSettings settings;
    @Inject VitalsRepository vitals;

    @Nullable private FragmentExerciseProgressBinding binding;
    private String exerciseId = "";
    private List<Workout> workouts = new ArrayList<>();
    private List<WorkoutSet> sets = new ArrayList<>();
    @Nullable private List<CustomExercise> custom;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.drillDown(this);
        exerciseId = requireArguments().getString("exerciseId", "");
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentExerciseProgressBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        FragmentExerciseProgressBinding b = binding;
        if (b == null) return;
        FitnessPage.fit(b.getRoot(), b.progressContent);
        FitnessPage.header(this, b.header, "");
        b.rangeGroup.addOnButtonCheckedListener((g, id, checked) -> {
            if (checked) render();
        });
        b.rowBodyWeight.setOnClickListener(v -> TabSwitcher.open(this, R.id.vitalsFragment));
        fitness.workouts().observe(getViewLifecycleOwner(), list -> {
            workouts = list != null ? list : new ArrayList<>();
            render();
        });
        fitness.allSets().observe(getViewLifecycleOwner(), list -> {
            sets = list != null ? list : new ArrayList<>();
            render();
        });
        fitness.customExercises().observe(getViewLifecycleOwner(), list -> {
            custom = list;
            render();
        });
        vitals.latest("Weight").observe(getViewLifecycleOwner(), this::showBodyWeight);
    }

    private long since() {
        FragmentExerciseProgressBinding b = binding;
        if (b == null) return 0;
        long now = System.currentTimeMillis();
        int checked = b.rangeGroup.getCheckedButtonId();
        if (checked == R.id.range1M) return now - 30 * DAY;
        if (checked == R.id.range3M) return now - 91 * DAY;
        return 0;
    }

    private void render() {
        FragmentExerciseProgressBinding b = binding;
        if (b == null) return;
        Context c = requireContext();
        String units = settings.units();
        WorkoutSet named = null;
        for (WorkoutSet s : sets) if (s.exerciseId.equals(exerciseId)) named = s;
        String name = new ExerciseNames(c, custom).name(exerciseId, named != null ? named.exerciseName : exerciseId);
        b.header.tvTitle.setText(name);

        List<ProgressSeries.Point> all = ProgressSeries.of(exerciseId, workouts, sets, 0);
        List<ProgressSeries.Point> shown = ProgressSeries.of(exerciseId, workouts, sets, since());
        boolean empty = all.isEmpty();
        b.tvProgressEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        b.chartProgress.setVisibility(shown.isEmpty() ? View.GONE : View.VISIBLE);
        b.rowKey.setVisibility(shown.isEmpty() ? View.GONE : View.VISIBLE);
        b.rangeGroup.setVisibility(empty ? View.GONE : View.VISIBLE);
        b.tvProgressBest.setVisibility(empty ? View.GONE : View.VISIBLE);
        b.tvProgressChange.setVisibility(shown.size() < 2 ? View.GONE : View.VISIBLE);
        b.tvOneRepMax.setVisibility(View.GONE);
        b.headSessions.setVisibility(empty ? View.GONE : View.VISIBLE);
        b.listSessions.removeAllViews();
        if (empty) return;

        ProgressSeries.Point top = all.get(0);
        for (ProgressSeries.Point p : all) if (p.kg() > top.kg() || (p.kg() == top.kg() && p.reps() > top.reps())) top = p;
        String best = top.kg() > 0 ? getString(R.string.fitness_set_line, top.reps(), FitnessFormat.weight(c, top.kg(), units))
                : getResources().getQuantityString(R.plurals.fitness_reps, top.reps(), top.reps());
        b.tvProgressBest.setText(best);
        b.tvProgressBest.setContentDescription(getString(R.string.fitness_progress_best, best));

        if (shown.size() >= 2) {
            ProgressSeries.Point first = shown.get(0), last = shown.get(shown.size() - 1);
            double diff = last.kg() - first.kg();
            String when = FitnessFormat.when(c, first.at());
            String amount = FitnessFormat.weight(c, Math.abs(diff), units);
            b.tvProgressChange.setText(Math.abs(diff) < 0.01 ? getString(R.string.fitness_progress_change_same, when)
                    : getString(diff > 0 ? R.string.fitness_progress_change_up : R.string.fitness_progress_change_down, amount, when));
        }
        if (!shown.isEmpty()) {
            b.chartProgress.setPoints(shown, i -> {
                ProgressSeries.Point p = shown.get(i);
                String set = getString(R.string.fitness_set_line, p.reps(), FitnessFormat.weight(c, p.kg(), units));
                String line = getString(R.string.fitness_chart_point, FitnessFormat.when(c, p.at()), set);
                return p.best() ? line + ", " + getString(R.string.fitness_key_best) : line;
            });
            b.chartProgress.setContentDescription(getString(R.string.fitness_chart_desc, name));
        }

        double oneRep = 0;
        for (ProgressSeries.Point p : all) oneRep = Math.max(oneRep, OneRepMax.estimate(p.kg(), p.reps()));
        if (oneRep > 0) {
            b.tvOneRepMax.setVisibility(View.VISIBLE);
            b.tvOneRepMax.setText(getString(R.string.fitness_progress_1rm, FitnessFormat.weight(c, oneRep, units)));
        }

        // Every session, newest first (opens the workout)
        List<Workout> done = new ArrayList<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (WorkoutSet s : sets) if (s.exerciseId.equals(exerciseId) && s.counts()) ids.add(s.workoutId);
        for (Workout w : workouts) if (!w.isGoing() && ids.contains(w.id)) done.add(w);
        Collections.sort(done, (x, y) -> Long.compare(y.startedAt, x.startedAt));
        for (Workout w : done) {
            List<String> lines = new ArrayList<>();
            for (WorkoutSet s : sets) {
                if (!s.workoutId.equals(w.id) || !s.exerciseId.equals(exerciseId) || !s.counts()) continue;
                lines.add(s.weightKg > 0 ? getString(R.string.fitness_set_line, s.reps, FitnessFormat.weight(c, s.weightKg, units))
                        : getResources().getQuantityString(R.plurals.fitness_reps, s.reps, s.reps));
            }
            ItemFitnessBestBinding row = ItemFitnessBestBinding.inflate(getLayoutInflater(), b.listSessions, false);
            row.tvBestName.setText(getString(R.string.fitness_join, FitnessFormat.when(c, w.startedAt), w.name));
            row.tvBestLine.setText(String.join(" · ", lines));
            row.getRoot().setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putString("workoutId", w.id);
                NavHostFragment.findNavController(this).navigate(R.id.workoutDetailFragment, args);
            });
            b.listSessions.addView(row.getRoot());
        }
    }

    private void showBodyWeight(@Nullable Vital v) {
        if (binding == null) return;
        double kg = 0;
        if (v != null && v.getValue1() != null) kg = FitnessFormat.parse(v.getValue1());
        binding.tvBodyWeight.setText(kg > 0
                ? getString(R.string.fitness_body_weight_line, FitnessFormat.weight(requireContext(), kg, settings.units()))
                : getString(R.string.fitness_body_weight_none));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
