package com.vitalflow.app.ui.fitness;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.R;
import com.vitalflow.app.data.fitness.CustomExercise;
import com.vitalflow.app.data.fitness.ExerciseLibrary;
import com.vitalflow.app.data.fitness.FitnessRepository;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.data.fitness.WorkoutSet;
import com.vitalflow.app.databinding.BottomSheetAddExerciseBinding;
import com.vitalflow.app.databinding.DialogCreateExerciseBinding;
import com.vitalflow.app.databinding.ItemExercisePickBinding;
import com.vitalflow.app.ui.lumen.ChoiceChips;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;

/**
 * Pick exercises to add (about 60 built in, plus your own): search, filter by muscle group, recent
 * ones first, several at once, or create one. The picked ids go back as a fragment result.
 */
@AndroidEntryPoint
public class AddExerciseSheet extends BottomSheetDialogFragment {

    public static final String TAG = "AddExercise";
    public static final String RESULT = "add_exercise";
    public static final String KEY_IDS = "ids";
    private static final String STATE_PICKED = "picked";
    private static final int RECENT = 5;

    @Inject FitnessRepository fitness;
    private final CompositeDisposable disposables = new CompositeDisposable();
    @Nullable private BottomSheetAddExerciseBinding binding;
    private final Set<String> picked = new LinkedHashSet<>();
    private List<CustomExercise> custom = new ArrayList<>();
    private List<String> recent = new ArrayList<>();
    private String muscle = ""; // "" = all

    public static void show(FragmentManager fm) {
        if (fm.isStateSaved() || fm.findFragmentByTag(TAG) != null) return;
        new AddExerciseSheet().show(fm, TAG);
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = BottomSheetAddExerciseBinding.inflate(inflater, container, false);
        if (state != null) {
            ArrayList<String> kept = state.getStringArrayList(STATE_PICKED);
            if (kept != null) picked.addAll(kept);
        }
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        binding.btnAddPicked.setOnClickListener(v -> {
            Bundle b = new Bundle();
            b.putStringArrayList(KEY_IDS, new ArrayList<>(picked));
            getParentFragmentManager().setFragmentResult(RESULT, b);
            dismiss();
        });
        ExerciseNames names = new ExerciseNames(requireContext(), null);
        addChip("", getString(R.string.fitness_muscle_all), true);
        for (String m : ExerciseLibrary.MUSCLES) addChip(m, names.muscleLabel(m), false);
        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                render();
            }
        });
        disposables.add(Single.zip(fitness.customExercisesNow(), fitness.workoutsNow(),
                        fitness.setsOf(fitness.personId()), Loaded::new)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::loaded, e -> AppLog.error("AddExerciseSheet", "Exercises not read", e)));
        render();
        return binding.getRoot();
    }

    private record Loaded(List<CustomExercise> custom, List<Workout> workouts, List<WorkoutSet> sets) {
    }

    private void loaded(Loaded l) {
        custom = l.custom();
        Map<String, Long> started = new HashMap<>();
        for (Workout w : l.workouts()) started.put(w.id, w.startedAt);
        Map<String, Long> last = new HashMap<>();
        for (WorkoutSet s : l.sets()) {
            Long at = started.get(s.workoutId);
            if (at != null && s.done) last.merge(s.exerciseId, at, Math::max);
        }
        recent = new ArrayList<>(last.keySet());
        recent.sort((a, b) -> Long.compare(last.get(b), last.get(a)));
        if (recent.size() > RECENT) recent = new ArrayList<>(recent.subList(0, RECENT));
        render();
    }

    private void addChip(String key, String label, boolean checked) {
        if (binding == null) return;
        Chip chip = (Chip) getLayoutInflater().inflate(R.layout.item_choice_chip, binding.chipsMuscle, false);
        chip.setId(View.generateViewId());
        chip.setText(label);
        chip.setChecked(checked);
        ChoiceChips.tint(chip, R.color.lumen_wash_green);
        chip.setOnCheckedChangeListener((c, on) -> {
            if (on) {
                muscle = key;
                render();
            }
        });
        binding.chipsMuscle.addView(chip);
    }

    private void render() {
        BottomSheetAddExerciseBinding b = binding;
        if (b == null) return;
        ExerciseNames names = new ExerciseNames(requireContext(), custom);
        String query = String.valueOf(b.etSearch.getText()).trim();
        String q = query.toLowerCase(Locale.getDefault());
        b.listExercises.removeAllViews();
        List<ExerciseNames.Item> all = names.all();
        boolean exact = false;
        if (q.isEmpty() && muscle.isEmpty() && !recent.isEmpty()) {
            label(getString(R.string.fitness_recently_done));
            for (String id : recent) {
                ExerciseNames.Item item = names.item(id);
                if (item != null) row(names, item);
            }
        }
        String group = null;
        for (ExerciseNames.Item item : all) {
            if (!muscle.isEmpty() && !muscle.equals(item.muscle())) continue;
            String n = item.name().toLowerCase(Locale.getDefault());
            if (!q.isEmpty() && !n.contains(q)) continue;
            if (n.equals(q)) exact = true;
            String heading = item.custom() ? getString(R.string.fitness_yours) : names.muscleLabel(item.muscle());
            if (!heading.equals(group)) {
                group = heading;
                label(heading);
            }
            row(names, item);
        }
        if (!query.isEmpty() && !exact) createRow(query);
        int n = picked.size();
        b.btnAddPicked.setEnabled(n > 0);
        b.btnAddPicked.setText(n > 0 ? getResources().getQuantityString(R.plurals.fitness_add_n, n, n)
                : getString(R.string.fitness_pick_some));
    }

    private void label(String text) {
        if (binding == null) return;
        TextView t = (TextView) getLayoutInflater().inflate(R.layout.item_section_label, binding.listExercises, false);
        t.setText(text);
        binding.listExercises.addView(t);
    }

    private void row(ExerciseNames names, ExerciseNames.Item item) {
        if (binding == null) return;
        ItemExercisePickBinding row = ItemExercisePickBinding.inflate(getLayoutInflater(), binding.listExercises, false);
        row.tvPickName.setText(item.name());
        row.tvPickLine.setText(getString(R.string.fitness_exercise_line, names.muscleLabel(item.muscle()),
                names.equipmentLabel(item.equipment())));
        boolean on = picked.contains(item.id());
        row.checkPick.setChecked(on);
        row.getRoot().setContentDescription(item.name());
        row.getRoot().setSelected(on);
        androidx.core.view.ViewCompat.setStateDescription(row.getRoot(), on ? getString(R.string.fitness_picked) : null);
        row.getRoot().setOnClickListener(v -> {
            if (!picked.remove(item.id())) picked.add(item.id());
            render();
        });
        binding.listExercises.addView(row.getRoot());
    }

    private void createRow(String name) {
        if (binding == null) return;
        ItemExercisePickBinding row = ItemExercisePickBinding.inflate(getLayoutInflater(), binding.listExercises, false);
        row.tvPickName.setText(getString(R.string.fitness_create_named, name));
        row.tvPickLine.setText(R.string.fitness_create_line);
        row.imgPick.setImageResource(R.drawable.ic_tb_pencil);
        row.checkPick.setVisibility(View.GONE);
        row.getRoot().setOnClickListener(v -> create(name));
        binding.listExercises.addView(row.getRoot());
    }

    private void create(String name) {
        DialogCreateExerciseBinding d = DialogCreateExerciseBinding.inflate(getLayoutInflater());
        d.etName.setText(name);
        ExerciseNames names = new ExerciseNames(requireContext(), null);
        Map<Integer, String> byChip = new HashMap<>();
        for (String m : ExerciseLibrary.MUSCLES) {
            Chip chip = (Chip) getLayoutInflater().inflate(R.layout.item_choice_chip, d.chipsMuscle, false);
            chip.setId(View.generateViewId());
            chip.setText(names.muscleLabel(m));
            ChoiceChips.tint(chip, R.color.lumen_wash_green);
            chip.setChecked(m.equals(muscle.isEmpty() ? ExerciseLibrary.MUSCLES.get(0) : muscle));
            byChip.put(chip.getId(), m);
            d.chipsMuscle.addView(chip);
        }
        new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_VitalFlow_Dialog)
                .setTitle(R.string.fitness_create_title)
                .setView(d.getRoot())
                .setNegativeButton(R.string.fitness_cancel, null)
                .setPositiveButton(R.string.fitness_create_save, (dlg, w) -> {
                    String typed = String.valueOf(d.etName.getText()).trim();
                    String m = byChip.get(d.chipsMuscle.getCheckedChipId());
                    if (typed.isEmpty() || m == null) return;
                    CustomExercise e = CustomExercise.create(typed, m, "Other");
                    disposables.add(fitness.saveExercise(e).observeOn(AndroidSchedulers.mainThread())
                            .subscribe(() -> {
                                custom.add(e);
                                picked.add(e.id);
                                if (binding != null) binding.etSearch.setText("");
                                render();
                            }, err -> AppLog.error("AddExerciseSheet", "Exercise not created", err)));
                })
                .show();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putStringArrayList(STATE_PICKED, new ArrayList<>(picked));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }
}
