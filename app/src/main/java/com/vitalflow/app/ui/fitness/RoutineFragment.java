package com.vitalflow.app.ui.fitness;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.vitalflow.app.R;
import com.vitalflow.app.data.fitness.CustomExercise;
import com.vitalflow.app.data.fitness.FitnessRepository;
import com.vitalflow.app.data.fitness.FitnessSettings;
import com.vitalflow.app.data.fitness.Rotation;
import com.vitalflow.app.data.fitness.Routine;
import com.vitalflow.app.data.fitness.RoutineEstimate;
import com.vitalflow.app.data.fitness.RoutineStep;
import com.vitalflow.app.data.fitness.TrainingKind;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.data.fitness.WorkoutSet;
import com.vitalflow.app.databinding.FragmentRoutineBinding;
import com.vitalflow.app.databinding.ItemFitnessRoutineExerciseBinding;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.utils.AppLog;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;

/** A routine: what's in it and Start. Edit is in the ⋯ menu; a workout going is resumed instead. */
@AndroidEntryPoint
public class RoutineFragment extends Fragment {

    @Inject FitnessRepository fitness;
    @Inject FitnessSettings settings;

    private final CompositeDisposable disposables = new CompositeDisposable();
    @Nullable private FragmentRoutineBinding binding;
    private String routineId = "";
    @Nullable private Routine routine;
    private List<Workout> workouts = new ArrayList<>();
    private List<WorkoutSet> sets = new ArrayList<>();
    @Nullable private List<CustomExercise> custom;
    @Nullable private Workout going;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.drillDown(this);
        routineId = requireArguments().getString("routineId", "");
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentRoutineBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        FragmentRoutineBinding b = binding;
        if (b == null) return;
        FitnessPage.fit(b.getRoot(), b.routineContent);
        FitnessPage.header(this, b.header, "");
        // Start sits above the gesture bar.
        int margin = ((ViewGroup.MarginLayoutParams) b.btnStartRoutine.getLayoutParams()).bottomMargin;
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(b.btnStartRoutine, (v, insets) -> {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.bottomMargin = margin + insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom;
            v.setLayoutParams(lp);
            return insets;
        });
        b.btnRoutineMenu.setOnClickListener(this::showMenu);
        b.btnStartRoutine.setOnClickListener(v -> {
            if (going != null) openWorkout(going.id);
            else if (routine != null) start(routine);
        });
        fitness.routines().observe(getViewLifecycleOwner(), list -> {
            routine = null;
            if (list != null) for (Routine r : list) if (r.id.equals(routineId)) routine = r;
            if (routine == null && !getViewLifecycleOwner().getLifecycle().getCurrentState()
                    .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return;
            if (routine == null && list != null) {
                // Deleted from its edit page: nothing left to show.
                NavHostFragment.findNavController(this).popBackStack();
                return;
            }
            render();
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
        fitness.going().observe(getViewLifecycleOwner(), w -> {
            going = w;
            render();
        });
    }

    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.getMenu().add(0, 1, 0, R.string.fitness_edit_routine).setIcon(R.drawable.ic_tb_pencil);
        menu.setForceShowIcon(true);
        menu.setOnMenuItemClickListener(item -> {
            Bundle args = new Bundle();
            args.putString("routineId", routineId);
            NavHostFragment.findNavController(this).navigate(R.id.routineEditFragment, args);
            return true;
        });
        menu.show();
    }

    private void start(Routine r) {
        disposables.add(fitness.start(r, getString(R.string.fitness_empty_workout_name))
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(w -> openWorkout(w.id), e -> AppLog.error("RoutineFragment", "Workout not started", e)));
    }

    private void openWorkout(String id) {
        if (binding == null) return;
        Bundle args = new Bundle();
        args.putString("workoutId", id);
        NavHostFragment.findNavController(this).navigate(R.id.workoutFragment, args);
    }

    private void render() {
        FragmentRoutineBinding b = binding;
        Routine r = routine;
        if (b == null || r == null) return;
        Context c = requireContext();
        ExerciseNames names = new ExerciseNames(c, custom);
        b.header.tvTitle.setText(r.name);
        TrainingKind kind = TrainingArt.of(r, names);
        TrainingArt.paint(b.imgHero, b.heroTile, kind, 0);

        Map<String, Long> last = Rotation.lastDone(workouts);
        Long at = last.get(r.id);
        String kindLabel = getString(TrainingArt.label(kind));
        b.tvEyebrow.setText(at == null ? getString(R.string.fitness_eyebrow_never, kindLabel)
                : getString(R.string.fitness_eyebrow_last, kindLabel, FitnessFormat.when(c, at)));

        List<RoutineStep> steps = RoutineStep.decode(r.steps);
        int totalSets = 0;
        for (RoutineStep s : steps) totalSets += Math.max(1, s.sets());
        int minutes = RoutineEstimate.minutes(steps);
        String about = minutes > 0 ? FitnessFormat.duration(c, minutes) : getString(R.string.fitness_no_value);
        b.tvMinutes.setText(about);
        b.tvSets.setText(String.valueOf(totalSets));
        // Weight lifted the last time this routine was done.
        Workout lastTime = null;
        for (Workout w : workouts) {
            if (w.isGoing() || !r.id.equals(w.routineId)) continue;
            if (lastTime == null || w.startedAt > lastTime.startedAt) lastTime = w;
        }
        double kg = 0;
        if (lastTime != null) for (WorkoutSet s : sets) if (s.workoutId.equals(lastTime.id) && s.counts()) kg += s.volumeKg();
        String lifted = kg > 0 ? FitnessFormat.weight(c, kg, settings.units()) : getString(R.string.fitness_no_value);
        b.tvLast.setText(lifted);
        b.tileMinutes.setContentDescription(getString(R.string.fitness_tile_desc, getString(R.string.fitness_tile_about), about));
        b.tileSets.setContentDescription(getString(R.string.fitness_tile_desc, getString(R.string.fitness_tile_sets),
                String.valueOf(totalSets)));
        b.tileLast.setContentDescription(getString(R.string.fitness_tile_desc, getString(R.string.fitness_tile_last), lifted));

        b.listSteps.removeAllViews();
        for (int i = 0; i < steps.size(); i++) {
            RoutineStep s = steps.get(i);
            ItemFitnessRoutineExerciseBinding row = ItemFitnessRoutineExerciseBinding.inflate(getLayoutInflater(), b.listSteps, false);
            String name = names.name(s.exerciseId(), s.exerciseName());
            String line = getString(R.string.fitness_routine_step, getString(R.string.fitness_sets_reps, Math.max(1, s.sets()), s.reps()),
                    FitnessFormat.clock(s.restSeconds() > 0 ? s.restSeconds() : settings.restSeconds()));
            row.tvStepNumber.setText(String.valueOf(i + 1));
            row.tvStepNumber.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    androidx.core.content.ContextCompat.getColor(c, TrainingArt.wash(kind))));
            row.tvStepName.setText(name);
            row.tvStepLine.setText(line);
            row.getRoot().setContentDescription(getString(R.string.fitness_routine_step_desc, name, line));
            row.getRoot().setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putString("exerciseId", s.exerciseId());
                NavHostFragment.findNavController(this).navigate(R.id.exerciseProgressFragment, args);
            });
            b.listSteps.addView(row.getRoot());
        }

        b.btnStartRoutine.setText(going != null ? R.string.dock_resume_workout : R.string.dock_start_workout);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }
}
