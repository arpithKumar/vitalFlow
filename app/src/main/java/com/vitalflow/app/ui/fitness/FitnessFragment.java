package com.vitalflow.app.ui.fitness;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.vitalflow.app.R;
import com.vitalflow.app.ai.safety.AiException;
import com.vitalflow.app.data.fitness.CustomExercise;
import com.vitalflow.app.data.fitness.FitnessForAi;
import com.vitalflow.app.data.fitness.FitnessRepository;
import com.vitalflow.app.data.fitness.FitnessSettings;
import com.vitalflow.app.data.fitness.Routine;
import com.vitalflow.app.data.fitness.RoutineStep;
import com.vitalflow.app.data.fitness.Rotation;
import com.vitalflow.app.data.fitness.RoutineEstimate;
import com.vitalflow.app.data.fitness.TodayPlan;
import com.vitalflow.app.data.fitness.TrainingKind;
import com.vitalflow.app.data.fitness.WeekGoal;
import com.vitalflow.app.data.fitness.WeekRings;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.data.fitness.WorkoutSet;
import com.vitalflow.app.data.people.CurrentPerson;
import com.vitalflow.app.data.people.PeopleRepository;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.databinding.FragmentFitnessBinding;
import com.vitalflow.app.databinding.ItemFitnessBestBinding;
import com.vitalflow.app.databinding.ItemFitnessRoutineBinding;
import com.vitalflow.app.databinding.ItemFitnessWorkoutBinding;
import com.vitalflow.app.privacy.AiNotAllowedException;
import com.vitalflow.app.ui.chatbot.GeminiKeyBottomSheet;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.ui.lumen.StatusBarFit;
import com.vitalflow.app.ui.main.DockActions;
import com.vitalflow.app.ui.people.WhoseBanner;
import com.vitalflow.app.ui.privacy.AiConsentSheet;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.UiUtils;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;

/**
 * The Fitness tab (docs/design/lumen-v5-fitness.html part 1) for whoever is shown: this week against
 * the goal, the coach line (yours only), routines with Start, recent workouts and personal bests.
 */
@AndroidEntryPoint
public class FitnessFragment extends Fragment implements DockActions {

    private static final int RECENT = 4;
    private static final int BESTS = 5;
    /** Set by the workout notification: open the workout that is going once it is known. */
    private static boolean openGoing;

    @Inject FitnessRepository fitness;
    @Inject FitnessSettings settings;
    @Inject PeopleRepository people;
    @Inject CurrentPerson currentPerson;
    @Inject GeminiRepository gemini;

    private final CompositeDisposable disposables = new CompositeDisposable();
    @Nullable private FragmentFitnessBinding binding;
    private List<Workout> workouts = new ArrayList<>();
    private List<Routine> routines = new ArrayList<>();
    private List<WorkoutSet> sets = new ArrayList<>();
    @Nullable private List<CustomExercise> custom;
    @Nullable private Workout going;
    private boolean coachBusy;
    /** The routine chip chosen; null = All. */
    @Nullable private TrainingKind kind;

    public static void openGoingWorkout() {
        openGoing = true;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.tab(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentFitnessBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        FragmentFitnessBinding b = binding;
        if (b == null) return;
        WhoseBanner.bind(getViewLifecycleOwner(), b.whose, people, currentPerson, R.string.whose_fitness, "Fitness");
        StatusBarFit.apply(b.getRoot(), b.fitnessContent, b.statusScrim, b.fitnessScroll, b.swipeRefresh);
        UiUtils.clearNavigationBar(b.fitnessContent);
        b.swipeRefresh.setOnRefreshListener(() -> {
            com.vitalflow.app.workers.HealthSyncWorker.schedule(requireContext());
            b.swipeRefresh.postDelayed(() -> {
                if (binding != null) binding.swipeRefresh.setRefreshing(false);
            }, 1500);
        });

        b.btnFitnessSettings.setOnClickListener(v -> nav().navigate(R.id.fitnessSettingsFragment));
        b.btnFitnessProgress.setOnClickListener(v -> nav().navigate(R.id.trainingProgressFragment));
        b.cardWeek.setOnClickListener(v -> nav().navigate(R.id.trainingProgressFragment));
        b.chipsKind.setOnCheckedStateChangeListener((g, ids) -> {
            Object tag = ids.isEmpty() ? null : g.findViewById(ids.get(0)).getTag();
            kind = tag instanceof TrainingKind k ? k : null;
            render();
        });
        b.btnNewRoutine.setOnClickListener(v -> editRoutine(""));
        b.btnAllWorkouts.setOnClickListener(v -> nav().navigate(R.id.allWorkoutsFragment));
        b.cardGoing.setOnClickListener(v -> {
            if (going != null) openWorkout(going.id);
        });
        b.cardCoach.setOnClickListener(v -> askCoach());

        getChildFragmentManager().setFragmentResultListener(StartWorkoutSheet.RESULT, getViewLifecycleOwner(), (key, r) -> {
            if (r.getBoolean(StartWorkoutSheet.KEY_NEW_ROUTINE)) {
                editRoutine("");
                return;
            }
            String id = r.getString(StartWorkoutSheet.KEY_ROUTINE, "");
            Routine routine = null;
            for (Routine x : routines) if (x.id.equals(id)) routine = x;
            start(routine);
        });

        fitness.workouts().observe(getViewLifecycleOwner(), list -> {
            workouts = list != null ? list : new ArrayList<>();
            render();
        });
        fitness.routines().observe(getViewLifecycleOwner(), list -> {
            routines = list != null ? list : new ArrayList<>();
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
            if (w != null && openGoing) {
                openGoing = false;
                openWorkout(w.id);
                return;
            }
            openGoing = false;
            render();
        });
        // The coach is the assistant, which is yours only: hidden while someone else is shown.
        currentPerson.id().observe(getViewLifecycleOwner(), id -> {
            if (binding != null) binding.cardCoach.setVisibility(currentPerson.isYou() ? View.VISIBLE : View.GONE);
        });
    }

    // ---- Dock ----
    @Override
    public void onDockPrimary() {
        if (going != null) openWorkout(going.id);
        else StartWorkoutSheet.show(getChildFragmentManager());
    }

    private void start(@Nullable Routine routine) {
        disposables.add(fitness.start(routine, getString(R.string.fitness_empty_workout_name))
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(w -> openWorkout(w.id), e -> AppLog.error("FitnessFragment", "Workout not started", e)));
    }

    private void openWorkout(String id) {
        if (binding == null) return;
        Bundle args = new Bundle();
        args.putString("workoutId", id);
        nav().navigate(R.id.workoutFragment, args);
    }

    /** The routine page (start, see its exercises; Edit is in its menu). */
    private void openRoutine(String id) {
        Bundle args = new Bundle();
        args.putString("routineId", id);
        nav().navigate(R.id.routineFragment, args);
    }

    private void editRoutine(String id) {
        Bundle args = new Bundle();
        args.putString("routineId", id);
        nav().navigate(R.id.routineEditFragment, args);
    }

    private androidx.navigation.NavController nav() {
        return NavHostFragment.findNavController(this);
    }

    // ---- Showing it ----
    private void render() {
        FragmentFitnessBinding b = binding;
        if (b == null) return;
        Context c = requireContext();
        ExerciseNames names = new ExerciseNames(c, custom);
        String units = settings.units();

        b.cardGoing.setVisibility(going != null ? View.VISIBLE : View.GONE);
        // A soft heartbeat while a workout runs (drawn; stays still with animations off).
        if (going != null) b.pulseGoing.start();
        else b.pulseGoing.stop();
        // The dock's capsule opens the workout going, so it says so.
        android.widget.TextView dock = requireActivity().findViewById(R.id.btnDockPrimary);
        if (dock != null) dock.setText(going != null ? R.string.dock_resume_workout : R.string.dock_start_workout);
        if (going != null) {
            b.tvGoing.setText(getString(R.string.fitness_going_line, going.name, FitnessFormat.time(c, going.startedAt)));
        }

        // This week: three rings
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now();
        int goal = settings.weekGoal();
        WeekRings rings = WeekRings.of(workouts, sets, goal, today, zone);
        int streak = WeekGoal.weeksInARow(workouts, goal, today, zone);
        b.ringsWeek.setShares(rings.workoutsShare(), rings.minutesShare(), rings.setsShare());
        b.tvRingWorkouts.setText(getResources().getQuantityString(R.plurals.fitness_ring_workouts, goal, rings.workouts(), goal));
        b.tvRingMinutes.setText(getString(R.string.fitness_ring_minutes, (int) rings.minutes(), (int) rings.minutesGoal()));
        b.tvRingSets.setText(getResources().getQuantityString(R.plurals.fitness_ring_sets, rings.sets(), rings.sets(),
                rings.setsLastWeek()));
        b.tvWeekNote.setText(rings.workouts() >= goal && streak <= 1 ? getString(R.string.fitness_week_met)
                : streak > 0 ? getResources().getQuantityString(R.plurals.fitness_week_note_streak, streak, streak)
                : getString(R.string.fitness_week_note));
        b.cardWeek.setContentDescription(getString(R.string.fitness_rings_desc, b.tvRingWorkouts.getText(),
                b.tvRingMinutes.getText(), b.tvRingSets.getText()) + " " + b.tvWeekNote.getText());

        Map<String, Integer> setCount = new HashMap<>();
        for (WorkoutSet s : sets) if (s.counts()) setCount.merge(s.workoutId, 1, Integer::sum);
        Map<String, Long> last = Rotation.lastDone(workouts);

        // Today: what's done (Health Connect's too), then the routine due
        TodayPlan plan = TodayPlan.of(workouts, routines, today, zone);
        b.listToday.removeAllViews();
        for (Workout w : plan.done()) {
            View row = workoutRow(getLayoutInflater(), b.listToday, w, setCount.getOrDefault(w.id, 0), v -> openDetail(w.id));
            row.setContentDescription(getString(R.string.fitness_today_done_desc, w.name));
            b.listToday.addView(row);
        }
        if (plan.due() != null) {
            b.listToday.addView(routineRow(b.listToday, plan.due(), names, last, true));
        } else if (plan.done().isEmpty()) {
            TextView none = new TextView(c);
            none.setText(R.string.fitness_today_nothing);
            none.setTextColor(ContextCompat.getColor(c, R.color.lumen_muted));
            none.setTextSize(14);
            int pad = getResources().getDimensionPixelSize(R.dimen.fitness_day_dot) / 3;
            none.setPadding(0, pad, 0, pad);
            b.listToday.addView(none);
        }

        // Routines: kind chips (only when there's more than one kind), the next one, then the rest
        Map<String, TrainingKind> kinds = new HashMap<>();
        java.util.EnumSet<TrainingKind> present = java.util.EnumSet.noneOf(TrainingKind.class);
        for (Routine r : routines) {
            TrainingKind k = TrainingArt.of(r, names);
            kinds.put(r.id, k);
            present.add(k);
        }
        if (kind != null && !present.contains(kind)) kind = null;
        showKindChips(b, present);
        List<Routine> shownRoutines = new ArrayList<>();
        for (Routine r : routines) if (kind == null || kinds.get(r.id) == kind) shownRoutines.add(r);
        Routine next = shownRoutines.isEmpty() ? null : Rotation.next(shownRoutines, workouts);
        showNext(b, next, next != null ? kinds.get(next.id) : TrainingKind.STRENGTH, last);
        b.listRoutines.removeAllViews();
        for (Routine r : shownRoutines) {
            if (next != null && r.id.equals(next.id)) continue;
            b.listRoutines.addView(routineRow(b.listRoutines, r, names, last, false));
        }
        b.tvNoRoutines.setText(routines.isEmpty() ? R.string.fitness_no_routines : R.string.fitness_no_routines_kind);
        b.tvNoRoutines.setVisibility(shownRoutines.isEmpty() ? View.VISIBLE : View.GONE);

        // Recent
        b.listRecent.removeAllViews();
        int shown = 0;
        for (Workout w : workouts) {
            if (w.isGoing()) continue;
            if (shown++ >= RECENT) break;
            b.listRecent.addView(workoutRow(getLayoutInflater(), b.listRecent, w, setCount.getOrDefault(w.id, 0),
                    v -> openDetail(w.id)));
        }
        b.tvNoWorkouts.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
        b.btnAllWorkouts.setVisibility(shown == 0 ? View.GONE : View.VISIBLE);

        // Personal bests: the heaviest work set of each exercise, most recently done first
        // Only finished workouts count: a set in the workout going isn't a best until it's saved.
        Map<String, Long> started = new HashMap<>();
        for (Workout w : workouts) if (!w.isGoing()) started.put(w.id, w.startedAt);
        Map<String, WorkoutSet> best = new LinkedHashMap<>();
        Map<String, Long> lastDone = new HashMap<>();
        for (WorkoutSet s : sets) {
            if (!s.counts() || s.weightKg <= 0 || !started.containsKey(s.workoutId)) continue;
            WorkoutSet cur = best.get(s.exerciseId);
            if (cur == null || s.weightKg > cur.weightKg) best.put(s.exerciseId, s);
            lastDone.merge(s.exerciseId, started.get(s.workoutId), Math::max);
        }
        List<WorkoutSet> bests = new ArrayList<>(best.values());
        bests.sort((x, y) -> Long.compare(lastDone.get(y.exerciseId), lastDone.get(x.exerciseId)));
        b.listBests.removeAllViews();
        for (int i = 0; i < Math.min(BESTS, bests.size()); i++) {
            WorkoutSet s = bests.get(i);
            ItemFitnessBestBinding row = ItemFitnessBestBinding.inflate(getLayoutInflater(), b.listBests, false);
            row.tvBestName.setText(names.name(s.exerciseId, s.exerciseName));
            row.tvBestLine.setText(getString(R.string.fitness_best_line, FitnessFormat.weight(c, s.weightKg, units),
                    s.reps, FitnessFormat.when(c, started.get(s.workoutId))));
            row.getRoot().setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putString("exerciseId", s.exerciseId);
                nav().navigate(R.id.exerciseProgressFragment, args);
            });
            b.listBests.addView(row.getRoot());
        }
        b.headBests.setVisibility(bests.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void openDetail(String id) {
        Bundle args = new Bundle();
        args.putString("workoutId", id);
        nav().navigate(R.id.workoutDetailFragment, args);
    }

    /** One finished workout, shared with All workouts. */
    static View workoutRow(LayoutInflater inflater, ViewGroup parent, Workout w, int sets, View.OnClickListener onTap) {
        ItemFitnessWorkoutBinding row = ItemFitnessWorkoutBinding.inflate(inflater, parent, false);
        Context c = parent.getContext();
        row.tvWorkoutName.setText(w.name);
        row.tvWorkoutLine.setText(FitnessFormat.line(c, w, sets));
        boolean hc = w.fromHealthConnect();
        row.tvWorkoutBadge.setVisibility(hc ? View.VISIBLE : View.GONE);
        if (hc) {
            row.imgWorkout.setImageResource(HealthConnectActivity.icon(w.activity));
            row.imgWorkout.setImageTintList(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(c, R.color.lumen_hue_blue)));
            row.ringWorkout.setColors(ContextCompat.getColor(c, R.color.lumen_hue_blue), ContextCompat.getColor(c, R.color.lumen_wash_blue));
        }
        row.getRoot().setOnClickListener(onTap);
        return row.getRoot();
    }

    /** A routine row: its kind's tile, name, exercises and when last done; tap opens it, Start begins it. */
    private View routineRow(ViewGroup parent, Routine r, ExerciseNames names, Map<String, Long> last, boolean due) {
        Context c = requireContext();
        ItemFitnessRoutineBinding row = ItemFitnessRoutineBinding.inflate(getLayoutInflater(), parent, false);
        TrainingKind k = TrainingArt.of(r, names);
        row.imgRoutine.setImageResource(TrainingArt.icon(k));
        row.imgRoutine.setImageTintList(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(c, TrainingArt.hue(k))));
        row.ringRoutine.setColors(ContextCompat.getColor(c, TrainingArt.hue(k)), ContextCompat.getColor(c, TrainingArt.wash(k)));
        List<RoutineStep> steps = RoutineStep.decode(r.steps);
        String count = getResources().getQuantityString(R.plurals.fitness_exercises, steps.size(), steps.size());
        Long at = last.get(r.id);
        row.tvRoutineName.setText(due ? getString(R.string.fitness_today_due, r.name) : r.name);
        row.tvRoutineLine.setText(at == null ? getString(R.string.fitness_routine_never, count)
                : getString(R.string.fitness_routine_line, count, FitnessFormat.when(c, at)));
        row.btnRoutineStart.setContentDescription(getString(R.string.fitness_start_routine, r.name));
        row.btnRoutineStart.setEnabled(going == null);
        row.btnRoutineStart.setOnClickListener(v -> start(r));
        row.getRoot().setOnClickListener(v -> openRoutine(r.id));
        return row.getRoot();
    }

    private void showKindChips(FragmentFitnessBinding b, java.util.Set<TrainingKind> present) {
        b.scrollKinds.setVisibility(present.size() > 1 ? View.VISIBLE : View.GONE);
        if (present.size() <= 1) return;
        if (b.chipsKind.getChildCount() != present.size() + 1) {
            b.chipsKind.removeAllViews();
            addKindChip(b, null, R.string.fitness_kind_all);
            for (TrainingKind k : TrainingKind.values()) if (present.contains(k)) addKindChip(b, k, TrainingArt.label(k));
        }
        for (int i = 0; i < b.chipsKind.getChildCount(); i++) {
            com.google.android.material.chip.Chip chip = (com.google.android.material.chip.Chip) b.chipsKind.getChildAt(i);
            boolean on = chip.getTag() == kind;
            if (chip.isChecked() != on) chip.setChecked(on);
        }
    }

    private void addKindChip(FragmentFitnessBinding b, @Nullable TrainingKind k, int label) {
        com.google.android.material.chip.Chip chip = (com.google.android.material.chip.Chip) getLayoutInflater()
                .inflate(R.layout.item_fitness_kind_chip, b.chipsKind, false);
        chip.setId(View.generateViewId());
        chip.setTag(k);
        chip.setText(label);
        if (k != null) chip.setChipIconResource(TrainingArt.icon(k));
        b.chipsKind.addView(chip);
    }

    private void showNext(FragmentFitnessBinding b, @Nullable Routine next, TrainingKind k, Map<String, Long> last) {
        b.cardNext.getRoot().setVisibility(next == null ? View.GONE : View.VISIBLE);
        if (next == null) return;
        Context c = requireContext();
        TrainingArt.paint(b.cardNext.imgNext, b.cardNext.nextTile, k, 0);
        List<RoutineStep> steps = RoutineStep.decode(next.steps);
        String count = getResources().getQuantityString(R.plurals.fitness_exercises, steps.size(), steps.size());
        int minutes = RoutineEstimate.minutes(steps);
        String line = minutes > 0 ? getString(R.string.fitness_next_kind, count, getString(R.string.fitness_about_minutes,
                com.vitalflow.app.utils.Bidi.wrap(FitnessFormat.duration(c, minutes)))) : count;
        b.cardNext.tvNextEyebrow.setText(getString(R.string.fitness_next_kind, getString(R.string.fitness_next_up), getString(TrainingArt.label(k))));
        b.cardNext.tvNextName.setText(next.name);
        Long at = last.get(next.id);
        b.cardNext.tvNextLine.setText(at == null ? getString(R.string.fitness_next_kind, line, getString(R.string.fitness_never_done))
                : getString(R.string.fitness_routine_line, line, FitnessFormat.when(c, at)));
        b.cardNext.getRoot().setOnClickListener(v -> openRoutine(next.id));
        b.cardNext.btnNextStart.setContentDescription(getString(R.string.fitness_start_named, next.name));
        b.cardNext.btnNextStart.setEnabled(going == null);
        b.cardNext.btnNextStart.setOnClickListener(v -> start(next));
    }

    // ---- Coach (AI; yours only) ----
    private void askCoach() {
        FragmentFitnessBinding b = binding;
        if (b == null || coachBusy || !currentPerson.isYou()) return;
        Context app = requireContext().getApplicationContext();
        String text = FitnessForAi.text(workouts, sets, settings.weekGoal(), LocalDate.now(), ZoneId.systemDefault());
        String signature = LocalDate.now() + "|" + text.hashCode();
        String kept = CoachCache.get(app, signature);
        if (kept != null) {
            b.tvCoach.setText(kept);
            return;
        }
        coachBusy = true;
        b.tvCoach.setText(R.string.fitness_coach_making);
        gemini.getFitnessCoach(text, new GeminiRepository.GeminiCallback() {
            @Override
            public void onSuccess(String reply) {
                coachBusy = false;
                CoachCache.put(app, signature, reply);
                if (binding != null) binding.tvCoach.setText(reply);
            }

            @Override
            public void onError(Throwable t) {
                coachBusy = false;
                if (binding == null) return;
                if (t instanceof AiNotAllowedException) {
                    binding.tvCoach.setText(R.string.fitness_coach_off);
                    binding.cardCoach.setOnClickListener(v -> AiConsentSheet.ensure(getChildFragmentManager(),
                            getViewLifecycleOwner(), requireContext(), FitnessFragment.this::retryCoach));
                } else if (t instanceof SecurityException) {
                    binding.tvCoach.setText(R.string.fitness_coach_key);
                    binding.cardCoach.setOnClickListener(v -> {
                        GeminiKeyBottomSheet sheet = new GeminiKeyBottomSheet();
                        sheet.setListener(FitnessFragment.this::retryCoach);
                        sheet.show(getParentFragmentManager(), "GeminiKey");
                    });
                } else {
                    binding.tvCoach.setText(AiException.messageFor(t));
                    binding.cardCoach.setOnClickListener(v -> retryCoach());
                }
            }
        });
    }

    private void retryCoach() {
        if (binding == null) return;
        binding.cardCoach.setOnClickListener(v -> askCoach());
        askCoach();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }
}
