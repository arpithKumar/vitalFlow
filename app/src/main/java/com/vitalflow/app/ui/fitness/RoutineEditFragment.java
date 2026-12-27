package com.vitalflow.app.ui.fitness;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.R;
import com.vitalflow.app.data.fitness.CustomExercise;
import com.vitalflow.app.data.fitness.FitnessRepository;
import com.vitalflow.app.data.fitness.FitnessSettings;
import com.vitalflow.app.data.fitness.Routine;
import com.vitalflow.app.data.fitness.RoutineStep;
import com.vitalflow.app.databinding.DialogEditStepBinding;
import com.vitalflow.app.databinding.FragmentRoutineEditBinding;
import com.vitalflow.app.databinding.ItemRoutineStepBinding;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;

/** New routine (routineId "") or edit one: name, exercises in order, sets/reps/rest each, delete. */
@AndroidEntryPoint
public class RoutineEditFragment extends Fragment {

    private static final int MAX_SETS = 10;
    private static final String STATE_NAME = "name";
    private static final String STATE_STEPS = "steps";

    @Inject FitnessRepository fitness;
    @Inject FitnessSettings settings;

    private final CompositeDisposable disposables = new CompositeDisposable();
    @Nullable private FragmentRoutineEditBinding binding;
    private String routineId = "";
    @Nullable private Routine routine;
    private final List<RoutineStep> steps = new ArrayList<>();
    @Nullable private List<CustomExercise> custom;
    private final StepAdapter adapter = new StepAdapter();
    @Nullable private ItemTouchHelper dragger;
    private boolean restored;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.drillDown(this);
        routineId = requireArguments().getString("routineId", "");
        if (savedInstanceState != null) {
            steps.addAll(RoutineStep.decode(savedInstanceState.getString(STATE_STEPS, "[]")));
            restored = true;
        }
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentRoutineEditBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        FragmentRoutineEditBinding b = binding;
        if (b == null) return;
        boolean isNew = routineId.isEmpty();
        FitnessPage.fit(b.getRoot(), b.routineContent);
        FitnessPage.header(this, b.header, getString(isNew ? R.string.fitness_routine_new : R.string.fitness_routine_edit));
        b.btnDeleteRoutine.setVisibility(isNew ? View.GONE : View.VISIBLE);
        b.listSteps.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.listSteps.setAdapter(adapter);
        dragger = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public boolean onMove(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder from, @NonNull RecyclerView.ViewHolder to) {
                move(from.getBindingAdapterPosition(), to.getBindingAdapterPosition());
                adapter.notifyItemRangeChanged(0, steps.size()); // move-up/down actions follow the new order
                return true;
            }

            @Override
            public boolean isLongPressDragEnabled() {
                return false; // the handle starts a drag
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder vh, int direction) {
            }
        });
        dragger.attachToRecyclerView(b.listSteps);

        b.btnAddStep.setOnClickListener(v -> AddExerciseSheet.show(getChildFragmentManager()));
        b.btnSaveRoutine.setOnClickListener(v -> save());
        b.btnDeleteRoutine.setOnClickListener(v -> askDelete());
        getChildFragmentManager().setFragmentResultListener(AddExerciseSheet.RESULT, getViewLifecycleOwner(), (k, r) -> {
            ArrayList<String> ids = r.getStringArrayList(AddExerciseSheet.KEY_IDS);
            if (ids == null) return;
            ExerciseNames names = new ExerciseNames(requireContext(), custom);
            int start = steps.size();
            for (String id : ids) steps.add(new RoutineStep(id, names.stored(id, id), 3, 10, 0));
            adapter.notifyItemRangeInserted(start, ids.size());
        });
        fitness.customExercises().observe(getViewLifecycleOwner(), list -> {
            custom = list;
            adapter.notifyItemRangeChanged(0, steps.size());
        });

        if (savedInstanceState != null) b.etRoutineName.setText(savedInstanceState.getString(STATE_NAME, ""));
        if (!isNew && !restored) {
            disposables.add(fitness.routine(routineId).observeOn(AndroidSchedulers.mainThread()).subscribe(r -> {
                routine = r;
                if (binding == null) return;
                binding.etRoutineName.setText(r.name);
                steps.clear();
                steps.addAll(RoutineStep.decode(r.steps));
                adapter.notifyItemRangeInserted(0, steps.size());
            }, e -> AppLog.error("RoutineEdit", "Routine not read", e)));
        } else if (!isNew) {
            disposables.add(fitness.routine(routineId).observeOn(AndroidSchedulers.mainThread())
                    .subscribe(r -> routine = r, e -> AppLog.error("RoutineEdit", "Routine not read", e)));
        }
    }

    private void move(int from, int to) {
        if (from < 0 || to < 0 || from >= steps.size() || to >= steps.size()) return;
        Collections.swap(steps, from, to);
        adapter.notifyItemMoved(from, to);
    }

    private void replace(int i, RoutineStep step) {
        steps.set(i, step);
        adapter.notifyItemChanged(i);
    }

    private void editStep(int i) {
        RoutineStep s = steps.get(i);
        DialogEditStepBinding d = DialogEditStepBinding.inflate(getLayoutInflater());
        d.etStepReps.setText(String.valueOf(s.reps()));
        int rest = s.restSeconds() > 0 ? s.restSeconds() : settings.restSeconds();
        d.etStepRest.setText(String.valueOf(rest));
        new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_VitalFlow_Dialog)
                .setTitle(new ExerciseNames(requireContext(), custom).name(s.exerciseId(), s.exerciseName()))
                .setView(d.getRoot())
                .setNegativeButton(R.string.fitness_cancel, null)
                .setPositiveButton(R.string.fitness_save, (dlg, w) -> {
                    int reps = parse(String.valueOf(d.etStepReps.getText()), s.reps());
                    int secs = parse(String.valueOf(d.etStepRest.getText()), rest);
                    reps = Math.max(1, Math.min(100, reps));
                    secs = Math.max(0, Math.min(600, secs));
                    replace(i, new RoutineStep(s.exerciseId(), s.exerciseName(), s.sets(), reps,
                            secs == settings.restSeconds() ? 0 : secs));
                })
                .show();
    }

    private static int parse(String text, int fallback) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void save() {
        FragmentRoutineEditBinding b = binding;
        if (b == null) return;
        String name = String.valueOf(b.etRoutineName.getText()).trim();
        if (name.isEmpty()) {
            b.layoutRoutineName.setError(getString(R.string.fitness_routine_needs_name));
            return;
        }
        b.layoutRoutineName.setError(null);
        if (steps.isEmpty()) {
            UiUtils.showCustomSnackbar(b.getRoot(), requireContext(), getString(R.string.fitness_routine_needs_exercise),
                    ContextCompat.getColor(requireContext(), R.color.lumen_ink),
                    ContextCompat.getColor(requireContext(), R.color.lumen_paper), R.drawable.ic_tb_alert_circle, null, null);
            return;
        }
        Routine r = routine != null ? routine : fitness.newRoutine(name);
        r.name = name;
        r.steps = RoutineStep.encode(steps);
        disposables.add(fitness.saveRoutine(r).observeOn(AndroidSchedulers.mainThread()).subscribe(() -> {
            if (binding != null) NavHostFragment.findNavController(this).popBackStack();
        }, e -> AppLog.error("RoutineEdit", "Routine not saved", e)));
    }

    private void askDelete() {
        Routine r = routine;
        if (r == null) return;
        new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_VitalFlow_Dialog)
                .setTitle(getString(R.string.fitness_delete_routine_title, r.name))
                .setMessage(R.string.fitness_delete_routine_body)
                .setNegativeButton(R.string.fitness_cancel, null)
                .setPositiveButton(R.string.fitness_delete_yes, (d, w) -> disposables.add(fitness.deleteRoutine(r)
                        .observeOn(AndroidSchedulers.mainThread()).subscribe(() -> {
                            if (binding != null) NavHostFragment.findNavController(this).popBackStack();
                        }, e -> AppLog.error("RoutineEdit", "Routine not deleted", e))))
                .show();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_STEPS, RoutineStep.encode(steps));
        if (binding != null) out.putString(STATE_NAME, String.valueOf(binding.etRoutineName.getText()));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        if (binding != null) binding.listSteps.setAdapter(null);
        dragger = null;
        binding = null;
    }

    // ---- The list ----
    private final class StepAdapter extends RecyclerView.Adapter<StepAdapter.Holder> {

        final class Holder extends RecyclerView.ViewHolder {
            final ItemRoutineStepBinding row;

            Holder(ItemRoutineStepBinding row) {
                super(row.getRoot());
                this.row = row;
            }
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new Holder(ItemRoutineStepBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            RoutineStep s = steps.get(position);
            String name = new ExerciseNames(h.itemView.getContext(), custom).name(s.exerciseId(), s.exerciseName());
            int rest = s.restSeconds() > 0 ? s.restSeconds() : settings.restSeconds();
            h.row.tvStepName.setText(name);
            h.row.tvStepLine.setText(getResources().getQuantityString(R.plurals.fitness_step_line, s.reps(), s.reps(), FitnessFormat.clock(rest)));
            h.row.tvStepSets.setText(getResources().getQuantityString(R.plurals.fitness_sets, s.sets(), s.sets()));
            h.row.btnStepFewer.setEnabled(s.sets() > 1);
            h.row.btnStepMore.setEnabled(s.sets() < MAX_SETS);
            h.row.btnStepFewer.setContentDescription(getString(R.string.fitness_fewer_sets, name));
            h.row.btnStepMore.setContentDescription(getString(R.string.fitness_more_sets, name));
            h.row.btnStepRemove.setContentDescription(getString(R.string.fitness_remove_step, name));
            h.row.bodyStep.setContentDescription(getString(R.string.fitness_step_edit, name));
            h.row.handleStep.setContentDescription(getString(R.string.fitness_drag, name));
            h.row.btnStepFewer.setOnClickListener(v -> at(h, i -> {
                RoutineStep x = steps.get(i);
                replace(i, new RoutineStep(x.exerciseId(), x.exerciseName(), Math.max(1, x.sets() - 1), x.reps(), x.restSeconds()));
            }));
            h.row.btnStepMore.setOnClickListener(v -> at(h, i -> {
                RoutineStep x = steps.get(i);
                replace(i, new RoutineStep(x.exerciseId(), x.exerciseName(), Math.min(MAX_SETS, x.sets() + 1), x.reps(), x.restSeconds()));
            }));
            h.row.btnStepRemove.setOnClickListener(v -> at(h, i -> {
                steps.remove(i);
                notifyItemRemoved(i);
            }));
            h.row.bodyStep.setOnClickListener(v -> at(h, RoutineEditFragment.this::editStep));
            h.row.handleStep.setOnTouchListener((v, e) -> {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN && dragger != null) dragger.startDrag(h);
                return false;
            });
            // Screen readers: move up / move down instead of dragging (old actions removed on reuse).
            Object old = h.itemView.getTag(R.id.tag_step_actions);
            if (old instanceof int[] ids) for (int id : ids) ViewCompat.removeAccessibilityAction(h.itemView, id);
            int up = position > 0 ? ViewCompat.addAccessibilityAction(h.itemView, getString(R.string.fitness_move_up), (v, a) -> {
                at(h, i -> move(i, i - 1));
                return true;
            }) : View.NO_ID;
            int down = position < steps.size() - 1 ? ViewCompat.addAccessibilityAction(h.itemView, getString(R.string.fitness_move_down), (v, a) -> {
                at(h, i -> move(i, i + 1));
                return true;
            }) : View.NO_ID;
            h.itemView.setTag(R.id.tag_step_actions, new int[]{up, down});
        }

        private void at(Holder h, java.util.function.IntConsumer action) {
            int i = h.getBindingAdapterPosition();
            if (i != RecyclerView.NO_POSITION && i < steps.size()) action.accept(i);
        }

        @Override
        public int getItemCount() {
            return steps.size();
        }
    }
}
