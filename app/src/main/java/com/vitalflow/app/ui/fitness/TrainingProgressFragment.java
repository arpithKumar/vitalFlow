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
import com.vitalflow.app.data.fitness.CustomExercise;
import com.vitalflow.app.data.fitness.FitnessRepository;
import com.vitalflow.app.data.fitness.FitnessSettings;
import com.vitalflow.app.data.fitness.TrainingBars;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.data.fitness.WorkoutSet;
import com.vitalflow.app.databinding.FragmentTrainingProgressBinding;
import com.vitalflow.app.databinding.ItemFitnessBestBinding;
import com.vitalflow.app.ui.lumen.GoalBarsView;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.utils.Bidi;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Training progress (Fitness tab › Progress, or the week rings): Week = the last 7 days, Month = this
 * month by week against the weekly goal, Year = the last 12 months. Totals, change, time and weight
 * lifted, and the exercises done in that time (each opens its chart).
 */
@AndroidEntryPoint
public class TrainingProgressFragment extends Fragment {

    @Inject FitnessRepository fitness;
    @Inject FitnessSettings settings;

    @Nullable private FragmentTrainingProgressBinding binding;
    private List<Workout> workouts = new ArrayList<>();
    private List<WorkoutSet> sets = new ArrayList<>();
    @Nullable private List<CustomExercise> custom;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.drillDown(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentTrainingProgressBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        FragmentTrainingProgressBinding b = binding;
        if (b == null) return;
        FitnessPage.fit(b.getRoot(), b.progressContent);
        FitnessPage.header(this, b.header, getString(R.string.fitness_progress_title));
        b.chartTraining.setColors(R.color.lumen_hue_green, R.color.lumen_wash_green);
        b.periodGroup.addOnButtonCheckedListener((g, id, checked) -> {
            if (checked) {
                b.tvBarDetail.setVisibility(View.GONE);
                render();
            }
        });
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
    }

    private TrainingBars.Period period() {
        FragmentTrainingProgressBinding b = binding;
        int id = b != null ? b.periodGroup.getCheckedButtonId() : View.NO_ID;
        if (id == R.id.periodMonth) return TrainingBars.Period.MONTH;
        if (id == R.id.periodYear) return TrainingBars.Period.YEAR;
        return TrainingBars.Period.WEEK;
    }

    private void render() {
        FragmentTrainingProgressBinding b = binding;
        if (b == null) return;
        Context c = requireContext();
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now();
        TrainingBars.Period period = period();
        int goal = settings.weekGoal();
        TrainingBars t = TrainingBars.of(workouts, sets, period, goal, today, zone);

        b.tvTotal.setText(getResources().getQuantityString(R.plurals.fitness_workouts_total, t.total(), t.total()));
        String before = getString(switch (period) {
            case WEEK -> R.string.fitness_before_week;
            case MONTH -> R.string.fitness_before_month;
            default -> R.string.fitness_before_year;
        });
        int diff = t.total() - t.previousTotal();
        b.tvDelta.setText(diff > 0 ? getResources().getQuantityString(R.plurals.fitness_delta_more, diff, diff, before)
                : diff < 0 ? getResources().getQuantityString(R.plurals.fitness_delta_fewer, -diff, -diff, before)
                : getString(R.string.fitness_delta_same, before));

        // Bars: a bar meets the goal only on Month (the goal is per week).
        List<GoalBarsView.Bar> bars = new ArrayList<>();
        String[] labels = new String[t.starts().size()];
        String[] spoken = new String[t.starts().size()];
        Locale locale = Locale.getDefault();
        DateTimeFormatter dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale);
        for (int i = 0; i < labels.length; i++) {
            LocalDate start = t.starts().get(i);
            int n = t.counts()[i];
            boolean met = t.goal() > 0 ? n >= t.goal() : n > 0;
            bars.add(new GoalBarsView.Bar(n, n > 0, met, i == t.current()));
            String when;
            switch (period) {
                case WEEK -> {
                    labels[i] = start.getDayOfWeek().getDisplayName(TextStyle.NARROW, locale);
                    when = start.getDayOfWeek().getDisplayName(TextStyle.FULL, locale) + " " + start.format(dayFormat);
                }
                case MONTH -> {
                    labels[i] = String.valueOf(start.getDayOfMonth());
                    when = getString(R.string.fitness_week_of, start.format(dayFormat));
                }
                default -> {
                    labels[i] = start.getMonth().getDisplayName(TextStyle.NARROW_STANDALONE, locale);
                    when = start.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, locale) + " " + start.getYear();
                }
            }
            spoken[i] = getString(R.string.fitness_bar_detail, Bidi.wrap(when),
                    getResources().getQuantityString(R.plurals.fitness_workouts_total, n, n));
        }
        b.chartTraining.setSpoken(i -> spoken[i]);
        b.chartTraining.setOnBarSelected(i -> {
            b.tvBarDetail.setVisibility(View.VISIBLE);
            b.tvBarDetail.setText(spoken[i]);
        });
        b.chartTraining.setData(bars, labels, t.goal(), t.goal() > 0 ? getString(R.string.fitness_goal_line, t.goal()) : null, -1);

        String time = FitnessFormat.duration(c, t.minutes());
        String lifted = FitnessFormat.weight(c, t.volumeKg(), settings.units());
        b.tvTime.setText(time);
        b.tvLifted.setText(lifted);
        b.tileTime.setContentDescription(getString(R.string.fitness_tile_desc, getString(R.string.fitness_tile_time), time));
        b.tileLifted.setContentDescription(getString(R.string.fitness_tile_desc, getString(R.string.fitness_tile_lifted), lifted));

        showExercises(b, t);
    }

    /** The exercises done in the period, most sets first; each opens its own chart. */
    private void showExercises(FragmentTrainingProgressBinding b, TrainingBars t) {
        Context c = requireContext();
        LocalDate from = t.starts().get(0);
        if (period() == TrainingBars.Period.MONTH) from = LocalDate.now().withDayOfMonth(1);
        long fromMs = from.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        Set<String> inPeriod = new HashSet<>();
        for (Workout w : workouts) if (!w.isGoing() && w.startedAt >= fromMs) inPeriod.add(w.id);
        Map<String, Integer> count = new HashMap<>();
        Map<String, String> stored = new LinkedHashMap<>();
        for (WorkoutSet s : sets) {
            if (!s.counts() || !inPeriod.contains(s.workoutId)) continue;
            count.merge(s.exerciseId, 1, Integer::sum);
            stored.putIfAbsent(s.exerciseId, s.exerciseName);
        }
        List<String> ids = new ArrayList<>(count.keySet());
        ids.sort((x, y) -> Integer.compare(count.get(y), count.get(x)));
        ExerciseNames names = new ExerciseNames(c, custom);
        b.listExercises.removeAllViews();
        for (String id : ids) {
            ItemFitnessBestBinding row = ItemFitnessBestBinding.inflate(getLayoutInflater(), b.listExercises, false);
            row.tvBestName.setText(names.name(id, stored.get(id)));
            int n = count.get(id);
            row.tvBestLine.setText(getResources().getQuantityString(R.plurals.fitness_sets, n, n));
            row.getRoot().setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putString("exerciseId", id);
                NavHostFragment.findNavController(this).navigate(R.id.exerciseProgressFragment, args);
            });
            b.listExercises.addView(row.getRoot());
        }
        b.headExercises.setVisibility(ids.isEmpty() ? View.GONE : View.VISIBLE);
        b.tvNoTraining.setVisibility(t.total() == 0 ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
