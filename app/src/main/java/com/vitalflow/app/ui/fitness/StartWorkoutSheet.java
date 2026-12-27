package com.vitalflow.app.ui.fitness;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.R;
import com.vitalflow.app.data.fitness.FitnessRepository;
import com.vitalflow.app.data.fitness.Routine;
import com.vitalflow.app.data.fitness.RoutineStep;
import com.vitalflow.app.data.fitness.Rotation;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.databinding.BottomSheetStartWorkoutBinding;
import com.vitalflow.app.databinding.ItemFitnessOptionBinding;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.UiUtils;

import java.util.List;
import java.util.Map;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;

/**
 * "Start a workout": the routine done longest ago first (so Push, Pull, Legs rotate by themselves),
 * the other routines, an empty workout, or a new routine. The choice goes back to the Fitness tab
 * as a fragment result ({@link #RESULT}).
 */
@AndroidEntryPoint
public class StartWorkoutSheet extends BottomSheetDialogFragment {

    public static final String TAG = "StartWorkout";
    public static final String RESULT = "start_workout";
    /** The routine's id, "" for an empty workout. */
    public static final String KEY_ROUTINE = "routine";
    public static final String KEY_NEW_ROUTINE = "new_routine";

    @Inject FitnessRepository fitness;
    private final CompositeDisposable disposables = new CompositeDisposable();
    @Nullable private BottomSheetStartWorkoutBinding binding;

    public static void show(FragmentManager fm) {
        if (fm.isStateSaved() || fm.findFragmentByTag(TAG) != null) return;
        new StartWorkoutSheet().show(fm, TAG);
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = BottomSheetStartWorkoutBinding.inflate(inflater, container, false);
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        disposables.add(Single.zip(fitness.routinesNow(), fitness.workoutsNow(), Choices::new)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::show, e -> {
                    AppLog.error("StartWorkoutSheet", "Routines not read", e);
                    show(new Choices(List.of(), List.of()));
                }));
        return binding.getRoot();
    }

    private record Choices(List<Routine> routines, List<Workout> workouts) {
    }

    private void show(Choices c) {
        if (binding == null) return;
        binding.listOptions.removeAllViews();
        Routine next = Rotation.next(c.routines(), c.workouts());
        Map<String, Long> last = Rotation.lastDone(c.workouts());
        if (next != null) {
            add(getString(R.string.fitness_start_next, next.name), getString(R.string.fitness_start_next_line),
                    R.drawable.ic_tb_player_play, () -> choose(next.id));
        }
        for (Routine r : c.routines()) {
            if (next != null && r.id.equals(next.id)) continue;
            int n = RoutineStep.decode(r.steps).size();
            String count = getResources().getQuantityString(R.plurals.fitness_exercises, n, n);
            Long at = last.get(r.id);
            add(r.name, at == null ? getString(R.string.fitness_routine_never, count)
                            : getString(R.string.fitness_routine_line, count, FitnessFormat.when(requireContext(), at)),
                    R.drawable.ic_tb_barbell, () -> choose(r.id));
        }
        add(getString(R.string.fitness_start_empty), getString(R.string.fitness_start_empty_line),
                R.drawable.ic_tb_plus, () -> choose(""));
        add(getString(R.string.fitness_start_new_routine), getString(R.string.fitness_start_new_routine_line),
                R.drawable.ic_tb_pencil, () -> {
                    Bundle b = new Bundle();
                    b.putBoolean(KEY_NEW_ROUTINE, true);
                    getParentFragmentManager().setFragmentResult(RESULT, b);
                    dismiss();
                });
    }

    private void add(String title, String line, @DrawableRes int icon, Runnable onTap) {
        if (binding == null) return;
        ItemFitnessOptionBinding row = ItemFitnessOptionBinding.inflate(getLayoutInflater(), binding.listOptions, false);
        row.tvOptionTitle.setText(title);
        row.tvOptionLine.setText(line);
        row.imgOption.setImageResource(icon);
        row.getRoot().setOnClickListener(v -> onTap.run());
        binding.listOptions.addView(row.getRoot());
    }

    private void choose(String routineId) {
        Bundle b = new Bundle();
        b.putString(KEY_ROUTINE, routineId);
        getParentFragmentManager().setFragmentResult(RESULT, b);
        dismiss();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }
}
