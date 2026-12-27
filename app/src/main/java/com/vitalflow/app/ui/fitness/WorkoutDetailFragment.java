package com.vitalflow.app.ui.fitness;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.R;
import com.vitalflow.app.data.fitness.CustomExercise;
import com.vitalflow.app.data.fitness.FitnessRepository;
import com.vitalflow.app.data.fitness.FitnessSettings;
import com.vitalflow.app.data.fitness.Routine;
import com.vitalflow.app.data.fitness.RoutineStep;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.data.fitness.WorkoutPlan;
import com.vitalflow.app.data.fitness.WorkoutSet;
import com.vitalflow.app.data.fitness.WorkoutSummary;
import com.vitalflow.app.data.fitness.PersonalBests;
import com.vitalflow.app.databinding.FragmentWorkoutDetailBinding;
import com.vitalflow.app.databinding.ItemDetailExerciseBinding;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;

/**
 * "Workout done" right after finishing (justFinished), and a past workout: time, sets, weight lifted,
 * new bests, "update the routine?" when the exercises changed, a note and every set. Workouts read
 * from Health Connect are shown but can't be changed here.
 */
@AndroidEntryPoint
public class WorkoutDetailFragment extends Fragment {

    @Inject FitnessRepository fitness;
    @Inject FitnessSettings settings;

    private final CompositeDisposable disposables = new CompositeDisposable();
    @Nullable private FragmentWorkoutDetailBinding binding;
    private String workoutId = "";
    private boolean justFinished;
    private boolean routineSaved;
    @Nullable private Workout workout;
    private List<WorkoutSet> sets = new ArrayList<>();
    private List<WorkoutSet> allSets = new ArrayList<>();
    private List<Workout> workouts = new ArrayList<>();
    @Nullable private List<CustomExercise> custom;
    private boolean routineAsked;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.drillDown(this);
        workoutId = requireArguments().getString("workoutId", "");
        justFinished = requireArguments().getBoolean("justFinished", false);
        routineAsked = savedInstanceState != null && savedInstanceState.getBoolean("asked");
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentWorkoutDetailBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        FragmentWorkoutDetailBinding b = binding;
        if (b == null) return;
        FitnessPage.fit(b.getRoot(), b.detailContent);
        FitnessPage.header(this, b.header, getString(justFinished ? R.string.fitness_done_title : R.string.fitness_title));
        b.btnDone.setOnClickListener(v -> {
            saveNote();
            NavHostFragment.findNavController(this).popBackStack();
        });
        b.btnDone.setVisibility(justFinished ? View.VISIBLE : View.GONE);
        b.btnSaveAsRoutine.setOnClickListener(v -> saveAsRoutine());
        if (justFinished && savedInstanceState == null) celebrate(b);
        else b.celebrate.setVisibility(justFinished ? View.VISIBLE : View.GONE);
        b.btnDeleteWorkout.setOnClickListener(v -> askDelete());
        b.btnKeepRoutine.setOnClickListener(v -> {
            routineAsked = true;
            b.cardUpdateRoutine.setVisibility(View.GONE);
        });

        fitness.workout(workoutId).observe(getViewLifecycleOwner(), w -> {
            if (w == null) {
                if (workout != null) NavHostFragment.findNavController(this).popBackStack(); // deleted
                return;
            }
            boolean first = workout == null;
            workout = w;
            if (first && binding != null && w.note != null) binding.etNote.setText(w.note);
            render();
            if (first) {
                offerRoutineUpdate();
                if (justFinished) readHeartRate(w);
            }
        });
        fitness.sets(workoutId).observe(getViewLifecycleOwner(), list -> {
            sets = list != null ? list : new ArrayList<>();
            render();
        });
        fitness.allSets().observe(getViewLifecycleOwner(), list -> {
            allSets = list != null ? list : new ArrayList<>();
            render();
        });
        fitness.workouts().observe(getViewLifecycleOwner(), list -> {
            workouts = list != null ? list : new ArrayList<>();
            render();
        });
        fitness.customExercises().observe(getViewLifecycleOwner(), list -> {
            custom = list;
            render();
        });
    }

    private void render() {
        FragmentWorkoutDetailBinding b = binding;
        Workout w = workout;
        if (b == null || w == null) return;
        Context c = requireContext();
        String units = settings.units();
        ExerciseNames names = new ExerciseNames(c, custom);
        boolean hc = w.fromHealthConnect();
        if (!justFinished) b.header.tvTitle.setText(w.name);
        b.tvDetailWhen.setText(justFinished ? w.name + " · " + FitnessFormat.fullDate(w.startedAt)
                : FitnessFormat.fullDate(w.startedAt) + " · " + FitnessFormat.time(c, w.startedAt));

        // Bests before this workout: sets of workouts started earlier
        Map<String, Long> started = new LinkedHashMap<>();
        for (Workout x : workouts) started.put(x.id, x.startedAt);
        List<WorkoutSet> before = new ArrayList<>();
        for (WorkoutSet s : allSets) {
            Long at = started.get(s.workoutId);
            if (at != null && at < w.startedAt) before.add(s);
        }
        WorkoutSummary summary = WorkoutSummary.of(w, sets, PersonalBests.heaviest(before));
        b.tvStatMinutes.setText(String.valueOf(summary.minutes()));
        b.tvStatMinutesLabel.setText(hc ? getString(R.string.fitness_done_minutes, getString(R.string.fitness_from_hc))
                : getString(R.string.fitness_minutes_short));
        b.tvStatSets.setText(String.valueOf(summary.sets()));
        b.colLifted.setVisibility(summary.volumeKg() > 0 ? View.VISIBLE : View.GONE);
        b.tvStatLifted.setText(FitnessFormat.weight(c, summary.volumeKg(), units));
        if (hc && w.distanceM > 0) {
            b.colLifted.setVisibility(View.VISIBLE);
            b.tvStatLifted.setText(getString(R.string.fitness_km, FitnessFormat.number(w.distanceM / 1000.0)));
        }

        List<String> fresh = summary.newBests();
        b.tvNewBests.setVisibility(fresh.isEmpty() ? View.GONE : View.VISIBLE);
        if (!fresh.isEmpty()) {
            Map<String, Double> heaviest = PersonalBests.heaviest(sets);
            List<String> parts = new ArrayList<>();
            for (String id : fresh) {
                WorkoutSet any = null;
                for (WorkoutSet s : sets) if (s.exerciseId.equals(id)) any = s;
                String n = names.name(id, any != null ? any.exerciseName : id);
                Double kg = heaviest.get(id);
                parts.add(kg != null ? n + " " + FitnessFormat.weight(c, kg, units) : n);
            }
            b.tvNewBests.setText(getString(R.string.fitness_join,
                    getResources().getQuantityString(R.plurals.fitness_new_bests, fresh.size(), fresh.size()),
                    String.join(", ", parts)));
        }

        b.tvReadOnly.setVisibility(hc ? View.VISIBLE : View.GONE);
        b.etNote.setEnabled(!hc);
        b.labelNote.setVisibility(hc && (w.note == null || w.note.isEmpty()) ? View.GONE : View.VISIBLE);
        b.layoutNote.setVisibility(b.labelNote.getVisibility());
        b.btnDeleteWorkout.setVisibility(hc ? View.GONE : View.VISIBLE);
        showWeekGoal(b);
        boolean ticked = false;
        for (WorkoutSet s : sets) ticked |= s.done;
        b.btnSaveAsRoutine.setVisibility(justFinished && !hc && w.routineId == null && !routineSaved && ticked
                ? View.VISIBLE : View.GONE);

        // Sets, per exercise in order
        Map<Integer, List<WorkoutSet>> groups = new LinkedHashMap<>();
        for (WorkoutSet s : sets) groups.computeIfAbsent(s.position, k -> new ArrayList<>()).add(s);
        b.listDetailSets.removeAllViews();
        for (List<WorkoutSet> group : groups.values()) {
            WorkoutSet first = group.get(0);
            ItemDetailExerciseBinding row = ItemDetailExerciseBinding.inflate(getLayoutInflater(), b.listDetailSets, false);
            row.tvDetailExercise.setText(names.name(first.exerciseId, first.exerciseName));
            List<String> lines = new ArrayList<>();
            for (WorkoutSet s : group) {
                String line = s.weightKg > 0 ? getString(R.string.fitness_set_line, s.reps, FitnessFormat.weight(c, s.weightKg, units))
                        : getResources().getQuantityString(R.plurals.fitness_reps, s.reps, s.reps);
                lines.add(s.warmup ? getString(R.string.fitness_warmup_short) + " " + line : line);
            }
            row.tvDetailSets.setText(String.join(" · ", lines));
            row.rowDetailExercise.setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putString("exerciseId", first.exerciseId);
                NavHostFragment.findNavController(this).navigate(R.id.exerciseProgressFragment, args);
            });
            b.listDetailSets.addView(row.getRoot());
        }
        b.labelSets.setVisibility(groups.isEmpty() ? View.GONE : View.VISIBLE);
    }

    // ---- Workout complete ----
    /** The trophy wiggles once and confetti falls (both still with animations off). */
    private void celebrate(FragmentWorkoutDetailBinding b) {
        b.celebrate.setVisibility(View.VISIBLE);
        // Under the trophy, the date line is centred like it.
        b.tvDetailWhen.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        ((android.view.ViewGroup.MarginLayoutParams) b.tvDetailWhen.getLayoutParams()).setMarginStart(0);
        b.lottieConfetti.setVisibility(View.GONE);
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        // The confetti file ends on a badge that would cover the trophy: hide it when it has fallen.
        b.lottieConfetti.setVisibility(View.VISIBLE);
        b.lottieConfetti.addAnimatorListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                b.lottieConfetti.setVisibility(View.GONE);
            }
        });
        b.lottieConfetti.playAnimation();
        android.animation.ObjectAnimator wiggle = android.animation.ObjectAnimator.ofFloat(b.imgTrophy,
                com.vitalflow.app.ui.lumen.MotionImageView.ROTATION, 0f, -14f, 12f, -8f, 5f, 0f);
        wiggle.setDuration(900);
        wiggle.setStartDelay(150);
        wiggle.start();
        b.getRoot().performHapticFeedback(android.os.Build.VERSION.SDK_INT >= 30
                ? android.view.HapticFeedbackConstants.CONFIRM : android.view.HapticFeedbackConstants.VIRTUAL_KEY);
    }

    /** Your own app workout: average heart rate from Health Connect over its time, when there is one. */
    private void readHeartRate(Workout w) {
        if (w.fromHealthConnect() || !w.personId.isEmpty() || w.endedAt <= w.startedAt) return;
        new com.vitalflow.app.utils.HealthConnectManager(requireContext().getApplicationContext())
                .readAvgHeartRateBetween(w.startedAt, w.endedAt, bpm -> {
                    if (binding != null && bpm > 0) {
                        binding.colBpm.setVisibility(View.VISIBLE);
                        binding.tvStatBpm.setText(String.valueOf(bpm));
                    }
                    return kotlin.Unit.INSTANCE;
                });
    }

    private void showWeekGoal(FragmentWorkoutDetailBinding b) {
        if (!justFinished) return;
        int goal = settings.weekGoal();
        int done = com.vitalflow.app.data.fitness.WeekGoal.thisWeek(workouts, java.time.LocalDate.now(), java.time.ZoneId.systemDefault());
        String line = getResources().getQuantityString(R.plurals.fitness_week_goal_line, goal, done, goal);
        b.tvWeekGoal.setText(line);
        b.blockWeekGoal.setContentDescription(line);
        float[] fill = new float[goal];
        for (int i = 0; i < goal; i++) fill[i] = i < done ? 1f : 0f;
        b.segWeekGoal.setFill(fill);
        b.blockWeekGoal.setVisibility(View.VISIBLE);
    }

    /** A workout started empty can become a routine (what was ticked, in order). */
    private void saveAsRoutine() {
        Workout w = workout;
        if (w == null) return;
        List<RoutineStep> steps =
                WorkoutPlan.stepsFrom(sets, new ArrayList<>(), settings.restSeconds());
        if (steps.isEmpty()) return;
        Routine r = fitness.newRoutine(w.name);
        r.steps = RoutineStep.encode(steps);
        disposables.add(fitness.saveRoutine(r).observeOn(AndroidSchedulers.mainThread()).subscribe(() -> {
            if (binding == null) return;
            routineSaved = true;
            binding.btnSaveAsRoutine.setVisibility(View.GONE);
            UiUtils.showCustomSnackbar(binding.getRoot(), requireContext(), getString(R.string.fitness_saved_as_routine, r.name),
                    ContextCompat.getColor(requireContext(), R.color.lumen_ink),
                    ContextCompat.getColor(requireContext(), R.color.lumen_paper), R.drawable.ic_tb_check, null, null);
        }, e -> AppLog.error("WorkoutDetailFragment", "Routine not saved", e)));
    }

    /** Right after finishing: if exercises were added or taken out, offer to update the routine. */
    private void offerRoutineUpdate() {
        Workout w = workout;
        // Whether it changed was decided on finishing, while unticked sets still existed.
        if (!justFinished || routineAsked || w == null || w.routineId == null
                || !requireArguments().getBoolean("routineChanged", false)) return;
        disposables.add(fitness.routine(w.routineId).observeOn(AndroidSchedulers.mainThread())
                .subscribe(r -> fitness.setsNow(w.id).observeOn(AndroidSchedulers.mainThread()).subscribe(done -> {
                    if (binding == null || routineAsked) return;
                    binding.cardUpdateRoutine.setVisibility(View.VISIBLE);
                    binding.tvUpdateRoutine.setText(getString(R.string.fitness_update_routine, r.name));
                    binding.btnUpdateRoutine.setOnClickListener(v -> updateRoutine(r, done));
                }, e -> AppLog.warn("WorkoutDetail", "Sets not read", e)),
                        e -> AppLog.warn("WorkoutDetail", "Routine not read", e)));
    }

    private void updateRoutine(Routine r, List<WorkoutSet> done) {
        routineAsked = true;
        disposables.add(fitness.updateRoutineFrom(r, done).observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    if (binding == null) return;
                    binding.cardUpdateRoutine.setVisibility(View.GONE);
                    UiUtils.showCustomSnackbar(binding.getRoot(), requireContext(), getString(R.string.fitness_routine_updated, r.name),
                            ContextCompat.getColor(requireContext(), R.color.lumen_ink),
                            ContextCompat.getColor(requireContext(), R.color.lumen_paper), R.drawable.ic_tb_check, null, null);
                }, e -> AppLog.error("WorkoutDetail", "Routine not updated", e)));
    }

    private void saveNote() {
        Workout w = workout;
        if (w == null || binding == null || w.fromHealthConnect()) return;
        String note = String.valueOf(binding.etNote.getText()).trim();
        if (note.equals(w.note == null ? "" : w.note)) return;
        w.note = note;
        fitness.saveWorkoutLater(w); // the screen may be closing

    }

    private void askDelete() {
        new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_VitalFlow_Dialog)
                .setTitle(R.string.fitness_delete_workout_title)
                .setMessage(R.string.fitness_delete_workout_body)
                .setNegativeButton(R.string.fitness_cancel, null)
                .setPositiveButton(R.string.fitness_delete_yes, (d, x) -> {
                    Workout w = workout;
                    if (w == null) return;
                    disposables.add(fitness.delete(w).subscribe(() -> { },
                            e -> AppLog.error("WorkoutDetail", "Workout not deleted", e)));
                })
                .show();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("asked", routineAsked);
    }

    @Override
    public void onPause() {
        super.onPause();
        saveNote();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }
}
