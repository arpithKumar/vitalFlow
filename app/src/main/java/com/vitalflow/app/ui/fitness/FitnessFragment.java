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
import com.vitalflow.app.data.fitness.WeekGoal;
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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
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
        b.rowWeek.setOnClickListener(v -> nav().navigate(R.id.fitnessSettingsFragment));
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
        // The dock's capsule opens the workout going, so it says so.
        android.widget.TextView dock = requireActivity().findViewById(R.id.btnDockPrimary);
        if (dock != null) dock.setText(going != null ? R.string.dock_resume_workout : R.string.dock_start_workout);
        if (going != null) {
            b.tvGoing.setText(getString(R.string.fitness_going_line, going.name, FitnessFormat.time(c, going.startedAt)));
        }

        // This week
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now();
        int goal = settings.weekGoal();
        int done = WeekGoal.thisWeek(workouts, today, zone);
        int streak = WeekGoal.weeksInARow(workouts, goal, today, zone);
        b.tvWeekCount.setText(getString(R.string.fitness_week_count, done, goal));
        b.ringWeek.setProgress(Math.min(1f, done / (float) goal));
        b.tvWeekTitle.setText(getResources().getQuantityString(R.plurals.fitness_week_title, goal, done, goal));
        b.tvWeekNote.setText(done >= goal && streak <= 1 ? getString(R.string.fitness_week_met)
                : streak > 0 ? getResources().getQuantityString(R.plurals.fitness_week_note_streak, streak, streak)
                : getString(R.string.fitness_week_note));
        b.rowWeek.setContentDescription(b.tvWeekTitle.getText() + ", " + b.tvWeekNote.getText() + ". "
                + getString(R.string.fitness_week_change_goal));
        showWeekStrip(b, today, zone);

        // Routines
        Map<String, Long> last = Rotation.lastDone(workouts);
        b.listRoutines.removeAllViews();
        for (Routine r : routines) {
            ItemFitnessRoutineBinding row = ItemFitnessRoutineBinding.inflate(getLayoutInflater(), b.listRoutines, false);
            int n = RoutineStep.decode(r.steps).size();
            String count = getResources().getQuantityString(R.plurals.fitness_exercises, n, n);
            Long at = last.get(r.id);
            row.tvRoutineName.setText(r.name);
            row.tvRoutineLine.setText(at == null ? getString(R.string.fitness_routine_never, count)
                    : getString(R.string.fitness_routine_line, count, FitnessFormat.when(c, at)));
            row.btnRoutineStart.setContentDescription(getString(R.string.fitness_start_routine, r.name));
            row.btnRoutineStart.setEnabled(going == null);
            row.btnRoutineStart.setOnClickListener(v -> start(r));
            row.getRoot().setOnClickListener(v -> editRoutine(r.id));
            b.listRoutines.addView(row.getRoot());
        }
        b.tvNoRoutines.setVisibility(routines.isEmpty() ? View.VISIBLE : View.GONE);

        // Recent
        Map<String, Integer> setCount = new HashMap<>();
        for (WorkoutSet s : sets) if (s.counts()) setCount.merge(s.workoutId, 1, Integer::sum);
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

    private void showWeekStrip(FragmentFitnessBinding b, LocalDate today, ZoneId zone) {
        Context c = requireContext();
        Set<LocalDate> trained = new HashSet<>();
        for (Workout w : workouts) if (!w.isGoing()) trained.add(FitnessFormat.day(w.startedAt));
        b.weekStrip.removeAllViews();
        LocalDate monday = WeekGoal.weekStart(today);
        int hue = ContextCompat.getColor(c, R.color.lumen_hue_green);
        int wash = ContextCompat.getColor(c, R.color.lumen_wash_green);
        int ink = ContextCompat.getColor(c, R.color.lumen_ink);
        int muted = ContextCompat.getColor(c, R.color.lumen_muted);
        int size = getResources().getDimensionPixelSize(R.dimen.fitness_day_dot);
        for (int i = 0; i < 7; i++) {
            LocalDate d = monday.plusDays(i);
            DayOfWeek dow = d.getDayOfWeek();
            boolean done = trained.contains(d);
            TextView day = new TextView(c);
            day.setGravity(android.view.Gravity.CENTER);
            day.setText(dow.getDisplayName(TextStyle.NARROW, Locale.getDefault()));
            day.setMaxLines(1);
            // A fixed circle: the letter shrinks to fit at large font sizes.
            androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(day, 8, 13, 1,
                    android.util.TypedValue.COMPLEX_UNIT_SP);
            day.setBackgroundResource(R.drawable.bg_lumen_circle);
            day.setBackgroundTintList(android.content.res.ColorStateList.valueOf(done ? hue : wash));
            day.setTextColor(done ? ContextCompat.getColor(c, R.color.lumen_paper) : d.isAfter(today) ? muted : ink);
            if (d.equals(today)) day.setTypeface(day.getTypeface(), android.graphics.Typeface.BOLD);
            String full = dow.getDisplayName(TextStyle.FULL, Locale.getDefault());
            day.setContentDescription(getString(done ? R.string.fitness_day_done : R.string.fitness_day_none, full));
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0, size, 1f);
            lp.setMarginStart(4);
            lp.setMarginEnd(4);
            android.widget.FrameLayout cell = new android.widget.FrameLayout(c);
            cell.setLayoutParams(lp);
            android.widget.FrameLayout.LayoutParams dp = new android.widget.FrameLayout.LayoutParams(size, size, android.view.Gravity.CENTER);
            cell.addView(day, dp);
            b.weekStrip.addView(cell);
        }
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
