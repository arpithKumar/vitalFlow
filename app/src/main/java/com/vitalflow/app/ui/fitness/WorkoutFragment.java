package com.vitalflow.app.ui.fitness;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.R;
import com.vitalflow.app.data.fitness.CustomExercise;
import com.vitalflow.app.data.fitness.FitnessRepository;
import com.vitalflow.app.data.fitness.FitnessSettings;
import com.vitalflow.app.data.fitness.LastTime;
import com.vitalflow.app.data.fitness.PersonalBests;
import com.vitalflow.app.data.fitness.RestClock;
import com.vitalflow.app.data.fitness.Routine;
import com.vitalflow.app.data.fitness.RoutineStep;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.data.fitness.WorkoutSet;
import com.vitalflow.app.databinding.DialogEditSetBinding;
import com.vitalflow.app.databinding.FragmentWorkoutBinding;
import com.vitalflow.app.databinding.ItemWorkoutExerciseBinding;
import com.vitalflow.app.databinding.ItemWorkoutSetBinding;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.ui.lumen.StatusBarFit;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;

/**
 * The workout going (docs/design/lumen-v5-fitness.html part 2). Sets are pre-filled from last time;
 * tap reps or weight to change them, tick a set to start the rest timer. A warm-up set (W) never
 * counts toward bests; a heavier work set than ever shows BEST. Leaving keeps the workout going
 * (with an ongoing notification), so it survives the app closing.
 */
@AndroidEntryPoint
public class WorkoutFragment extends Fragment {

    @Inject FitnessRepository fitness;
    @Inject FitnessSettings settings;

    private final CompositeDisposable disposables = new CompositeDisposable();
    private final Handler handler = new Handler(Looper.getMainLooper());
    @Nullable private FragmentWorkoutBinding binding;
    private String workoutId = "";
    @Nullable private Workout workout;
    @Nullable private Routine routine;
    private List<WorkoutSet> sets = new ArrayList<>();
    private List<WorkoutSet> allSets = new ArrayList<>();
    private List<Workout> workouts = new ArrayList<>();
    @Nullable private List<CustomExercise> custom;
    private boolean restWasRunning;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            showClock();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.drillDown(this);
        workoutId = requireArguments().getString("workoutId", "");
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentWorkoutBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        FragmentWorkoutBinding b = binding;
        if (b == null) return;
        StatusBarFit.apply(b.getRoot(), b.workoutContent, b.statusScrim, b.workoutScroll, null);
        UiUtils.clearNavigationBar(b.workoutContent);
        // The rest bar floats above the gesture bar, not on it.
        android.view.ViewGroup.MarginLayoutParams restLp = (android.view.ViewGroup.MarginLayoutParams) b.restBar.getLayoutParams();
        int restMargin = restLp.bottomMargin;
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(b.restBar, (v, insets) -> {
            restLp.bottomMargin = restMargin + insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom;
            v.setLayoutParams(restLp);
            return insets;
        });
        b.btnBack.setOnClickListener(v -> NavHostFragment.findNavController(this).popBackStack());
        b.btnAddExercise.setOnClickListener(v -> AddExerciseSheet.show(getChildFragmentManager()));
        b.btnFinish.setOnClickListener(v -> finish());
        b.btnDiscard.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_VitalFlow_Dialog)
                .setTitle(R.string.fitness_discard_title)
                .setMessage(R.string.fitness_discard_body)
                .setNegativeButton(R.string.fitness_cancel, null)
                .setPositiveButton(R.string.fitness_discard_yes, (d, w) -> discard())
                .show());
        b.btnRestMore.setOnClickListener(v -> {
            RestTimer.plus30(requireContext());
            showClock();
        });
        b.btnRestSkip.setOnClickListener(v -> {
            RestTimer.skip(requireContext());
            showClock();
        });
        getChildFragmentManager().setFragmentResultListener(AddExerciseSheet.RESULT, getViewLifecycleOwner(), (k, r) -> {
            ArrayList<String> ids = r.getStringArrayList(AddExerciseSheet.KEY_IDS);
            if (ids == null || ids.isEmpty() || workout == null) return;
            ExerciseNames names = new ExerciseNames(requireContext(), custom);
            List<String[]> picked = new ArrayList<>();
            for (String id : ids) picked.add(new String[]{id, names.stored(id, id)});
            disposables.add(fitness.addExercises(workout, picked).observeOn(AndroidSchedulers.mainThread())
                    .subscribe(() -> { }, e -> AppLog.error("WorkoutFragment", "Exercises not added", e)));
        });

        fitness.workout(workoutId).observe(getViewLifecycleOwner(), w -> {
            if (w == null) return; // discarded (or not saved yet)
            boolean first = workout == null;
            workout = w;
            if (binding != null) binding.tvWorkoutTitle.setText(w.name);
            RestTimer.workout(requireContext(), w.id, w.name, w.startedAt);
            if (first && w.routineId != null) {
                disposables.add(fitness.routine(w.routineId).observeOn(AndroidSchedulers.mainThread())
                        .subscribe(r -> routine = r, e -> AppLog.warn("WorkoutFragment", "Routine not read", e)));
            }
            if (!w.isGoing()) openDetail(); // finished on another screen or phone
            render();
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

    @Override
    public void onStart() {
        super.onStart();
        RestTimer.away(requireContext(), false);
        handler.removeCallbacks(tick);
        tick.run();
    }

    @Override
    public void onStop() {
        super.onStop();
        handler.removeCallbacks(tick);
        // Away from the screen: the notification shows the workout and the rest, the alarm buzzes.
        if (workout != null && workout.isGoing() && !requireActivity().isChangingConfigurations()) {
            RestTimer.away(requireContext(), true);
        }
    }

    // ---- Showing it ----
    private void render() {
        FragmentWorkoutBinding b = binding;
        if (b == null || workout == null) return;
        Context c = requireContext();
        ExerciseNames names = new ExerciseNames(c, custom);
        String units = settings.units();
        List<WorkoutSet> before = new ArrayList<>();
        for (WorkoutSet s : allSets) if (!s.workoutId.equals(workoutId)) before.add(s);
        List<Workout> past = new ArrayList<>();
        for (Workout w : workouts) if (!w.id.equals(workoutId)) past.add(w);
        Map<String, Double> bests = PersonalBests.heaviest(before);

        Map<Integer, List<WorkoutSet>> byExercise = new LinkedHashMap<>();
        for (WorkoutSet s : sets) byExercise.computeIfAbsent(s.position, k -> new ArrayList<>()).add(s);

        int scroll = b.workoutScroll.getScrollY();
        b.listExercises.removeAllViews();
        for (Map.Entry<Integer, List<WorkoutSet>> e : byExercise.entrySet()) {
            List<WorkoutSet> group = e.getValue();
            WorkoutSet first = group.get(0);
            String name = names.name(first.exerciseId, first.exerciseName);
            ItemWorkoutExerciseBinding block = ItemWorkoutExerciseBinding.inflate(getLayoutInflater(), b.listExercises, false);
            block.tvExerciseName.setText(name);
            List<WorkoutSet> last = LastTime.of(first.exerciseId, past, before);
            block.tvExerciseLast.setText(last.isEmpty() ? getString(R.string.fitness_last_time_none)
                    : getString(R.string.fitness_last_time, lastLine(c, last, units)));
            block.headExercise.setOnClickListener(v -> openProgress(first.exerciseId));
            block.btnExerciseMenu.setContentDescription(getString(R.string.fitness_exercise_options, name));
            block.btnExerciseMenu.setOnClickListener(v -> exerciseMenu(v, first));
            Double best = bests.get(first.exerciseId);
            int number = 0;
            for (WorkoutSet s : group) {
                if (!s.warmup) number++;
                block.listSets.addView(setRow(block, s, number, best != null && best > 0 && s.counts() && s.weightKg > best, units));
            }
            block.btnAddSet.setOnClickListener(v -> disposables.add(fitness.addSet(workout, group)
                    .subscribe(() -> { }, err -> AppLog.error("WorkoutFragment", "Set not added", err))));
            b.listExercises.addView(block.getRoot());
        }
        b.workoutScroll.post(() -> {
            if (binding != null) binding.workoutScroll.scrollTo(0, scroll);
        });
    }

    private String lastLine(Context c, List<WorkoutSet> last, String units) {
        double heaviest = 0;
        for (WorkoutSet s : last) heaviest = Math.max(heaviest, s.weightKg);
        String sr = getString(R.string.fitness_sets_reps, last.size(), last.get(0).reps);
        return heaviest > 0 ? sr + " · " + FitnessFormat.weight(c, heaviest, units) : sr;
    }

    private View setRow(ItemWorkoutExerciseBinding block, WorkoutSet s, int number, boolean isBest, String units) {
        Context c = requireContext();
        ItemWorkoutSetBinding row = ItemWorkoutSetBinding.inflate(getLayoutInflater(), block.listSets, false);
        row.tvSetIndex.setText(s.warmup ? getString(R.string.fitness_warmup_short) : String.valueOf(number));
        row.tvSetReps.setText(getResources().getQuantityString(R.plurals.fitness_reps, s.reps, s.reps));
        String weight = FitnessFormat.weight(c, s.weightKg, units);
        row.tvSetWeight.setText(weight);
        row.tvSetBest.setVisibility(isBest ? View.VISIBLE : View.GONE);
        int label = s.warmup ? 0 : number;
        row.tvSetReps.setContentDescription(getString(R.string.fitness_set_reps_edit, label));
        row.tvSetWeight.setContentDescription(getString(R.string.fitness_set_weight_edit, label));
        row.rowSet.setContentDescription(s.warmup ? getResources().getQuantityString(R.plurals.fitness_set_warmup_desc, s.reps, s.reps, weight)
                : getResources().getQuantityString(R.plurals.fitness_set_desc, s.reps, number, s.reps, weight));
        row.tvSetReps.setOnClickListener(v -> editSet(s, false));
        row.tvSetWeight.setOnClickListener(v -> editSet(s, true));
        row.btnSetTick.setContentDescription(getString(s.done ? R.string.fitness_set_untick : R.string.fitness_set_tick, label));
        int hue = ContextCompat.getColor(c, R.color.lumen_hue_green);
        if (s.done) {
            row.btnSetTick.setBackgroundTintList(android.content.res.ColorStateList.valueOf(hue));
            row.btnSetTick.setIconTint(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(c, R.color.lumen_paper)));
        }
        row.btnSetTick.setOnClickListener(v -> toggle(v, s));
        row.rowSet.setOnLongClickListener(v -> {
            setMenu(v, s, label);
            return true;
        });
        return row.getRoot();
    }

    private void toggle(View v, WorkoutSet s) {
        s.done = !s.done;
        if (s.done) v.performHapticFeedback(android.os.Build.VERSION.SDK_INT >= 30
                ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY);
        disposables.add(fitness.saveSet(s).subscribe(() -> { }, e -> AppLog.error("WorkoutFragment", "Set not saved", e)));
        if (s.done) startRest(s);
    }

    /** Ticking a set starts the rest (the routine's rest for this exercise, else the setting). */
    private void startRest(WorkoutSet ticked) {
        WorkoutSet next = null;
        List<WorkoutSet> ordered = new ArrayList<>(sets);
        ordered.sort((a, b) -> a.position != b.position ? Integer.compare(a.position, b.position) : Integer.compare(a.setIndex, b.setIndex));
        for (WorkoutSet s : ordered) {
            if (!s.done && !s.id.equals(ticked.id)) {
                next = s;
                break;
            }
        }
        if (next == null) return; // the last set: nothing to rest for
        int seconds = settings.restSeconds();
        if (routine != null) {
            for (RoutineStep step : RoutineStep.decode(routine.steps)) {
                if (step.exerciseId().equals(ticked.exerciseId) && step.restSeconds() > 0) seconds = step.restSeconds();
            }
        }
        int setNumber = 0;
        for (WorkoutSet s : ordered) if (s.position == next.position && !s.warmup && s.setIndex <= next.setIndex) setNumber++;
        ExerciseNames names = new ExerciseNames(requireContext(), custom);
        RestTimer.start(requireContext(), seconds, names.name(next.exerciseId, next.exerciseName), Math.max(1, setNumber));
        showClock();
    }

    private void showClock() {
        FragmentWorkoutBinding b = binding;
        if (b == null) return;
        long now = System.currentTimeMillis();
        if (workout != null) {
            long secs = (now - workout.startedAt) / 1000;
            b.tvElapsed.setText(FitnessFormat.clock(secs));
            b.tvElapsed.setContentDescription(getString(R.string.fitness_elapsed_desc, FitnessFormat.clock(secs)));
        }
        RestTimer.State state = RestTimer.state(requireContext());
        RestClock rest = state != null && state.workoutId().equals(workoutId) ? state.rest() : null;
        boolean running = rest != null && rest.running(now);
        b.restBar.setVisibility(running ? View.VISIBLE : View.GONE);
        if (running) b.tvRest.setText(getString(R.string.fitness_rest, FitnessFormat.clock(rest.secondsLeft(now))));
        if (restWasRunning && !running && rest != null) {
            // Rest is over while the screen is in view: a buzz, like the notification would.
            b.getRoot().performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            RestTimer.skip(requireContext());
        }
        restWasRunning = running;
    }

    // ---- Changing sets ----
    private void editSet(WorkoutSet s, boolean weightFirst) {
        String units = settings.units();
        DialogEditSetBinding d = DialogEditSetBinding.inflate(getLayoutInflater());
        d.labelWeight.setText(getString(R.string.fitness_edit_weight, getString(
                com.vitalflow.app.data.fitness.Units.LB.equals(units) ? R.string.fitness_unit_lb : R.string.fitness_unit_kg)));
        d.etReps.setText(String.valueOf(s.reps));
        double shown = com.vitalflow.app.data.fitness.Units.show(s.weightKg, units);
        d.etWeight.setText(shown > 0 ? FitnessFormat.number(shown) : "");
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_VitalFlow_Dialog)
                .setTitle(new ExerciseNames(requireContext(), custom).name(s.exerciseId, s.exerciseName))
                .setView(d.getRoot())
                .setNegativeButton(R.string.fitness_cancel, null)
                .setPositiveButton(R.string.fitness_save, (dlg, w) -> {
                    int reps = parseInt(String.valueOf(d.etReps.getText()));
                    double weight = FitnessFormat.parse(String.valueOf(d.etWeight.getText()));
                    if (reps >= 0 && reps <= 999) s.reps = reps;
                    if (weight >= 0 && weight <= 2000) s.weightKg = com.vitalflow.app.data.fitness.Units.toKg(weight, units);
                    else if (String.valueOf(d.etWeight.getText()).trim().isEmpty()) s.weightKg = 0;
                    disposables.add(fitness.saveSet(s).subscribe(() -> { }, e -> AppLog.error("WorkoutFragment", "Set not saved", e)));
                })
                .create();
        dialog.setOnShowListener(x -> {
            View field = weightFirst ? d.etWeight : d.etReps;
            field.requestFocus();
            if (weightFirst) d.etWeight.selectAll();
            else d.etReps.selectAll();
            if (dialog.getWindow() != null) {
                dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            }
        });
        dialog.show();
    }

    private static int parseInt(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void setMenu(View anchor, WorkoutSet s, int number) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.getMenu().add(0, 1, 0, s.warmup ? R.string.fitness_set_work : R.string.fitness_set_warmup);
        menu.getMenu().add(0, 2, 1, R.string.fitness_set_delete);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                s.warmup = !s.warmup;
                disposables.add(fitness.saveSet(s).subscribe(() -> { }, e -> AppLog.error("WorkoutFragment", "Set not saved", e)));
            } else {
                disposables.add(fitness.deleteSet(s).subscribe(() -> { }, e -> AppLog.error("WorkoutFragment", "Set not deleted", e)));
            }
            return true;
        });
        menu.show();
    }

    private void exerciseMenu(View anchor, WorkoutSet first) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.getMenu().add(0, 1, 0, R.string.fitness_exercise_progress);
        menu.getMenu().add(0, 2, 1, R.string.fitness_exercise_remove);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) openProgress(first.exerciseId);
            else if (workout != null) {
                disposables.add(fitness.removeExercise(workout, first.position)
                        .subscribe(() -> { }, e -> AppLog.error("WorkoutFragment", "Exercise not removed", e)));
            }
            return true;
        });
        menu.show();
    }

    private void openProgress(String exerciseId) {
        Bundle args = new Bundle();
        args.putString("exerciseId", exerciseId);
        NavHostFragment.findNavController(this).navigate(R.id.exerciseProgressFragment, args);
    }

    // ---- Ending ----
    private void finish() {
        if (workout == null) return;
        boolean any = false;
        for (WorkoutSet s : sets) any |= s.done;
        if (!any) {
            if (binding != null) {
                UiUtils.showCustomSnackbar(binding.getRoot(), requireContext(), getString(R.string.fitness_finish_none),
                        ContextCompat.getColor(requireContext(), R.color.lumen_ink),
                        ContextCompat.getColor(requireContext(), R.color.lumen_paper), R.drawable.ic_tb_alert_circle, null, null);
            }
            return;
        }
        Context app = requireContext().getApplicationContext();
        disposables.add(fitness.finish(workout).observeOn(AndroidSchedulers.mainThread())
                .subscribe(done -> {
                    RestTimer.clear(app);
                    openDetail();
                }, e -> AppLog.error("WorkoutFragment", "Workout not finished", e)));
    }

    private void openDetail() {
        if (binding == null || !isAdded()) return;
        RestTimer.clear(requireContext());
        Bundle args = new Bundle();
        args.putString("workoutId", workoutId);
        args.putBoolean("justFinished", true);
        NavHostFragment.findNavController(this).navigate(R.id.workoutDetailFragment, args,
                new NavOptions.Builder().setPopUpTo(R.id.workoutFragment, true).build());
    }

    private void discard() {
        if (workout == null) return;
        Context app = requireContext().getApplicationContext();
        Workout w = workout;
        workout = null;
        RestTimer.clear(app);
        disposables.add(fitness.discard(w).observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    if (binding != null) NavHostFragment.findNavController(this).popBackStack();
                }, e -> AppLog.error("WorkoutFragment", "Workout not discarded", e)));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        handler.removeCallbacks(tick);
        disposables.clear();
        binding = null;
    }
}
