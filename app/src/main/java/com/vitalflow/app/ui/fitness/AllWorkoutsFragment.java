package com.vitalflow.app.ui.fitness;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.vitalflow.app.R;
import com.vitalflow.app.data.fitness.FitnessRepository;
import com.vitalflow.app.data.fitness.WeekGoal;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.data.fitness.WorkoutSet;
import com.vitalflow.app.databinding.FragmentAllWorkoutsBinding;
import com.vitalflow.app.ui.lumen.Motion;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/** Every finished workout, newest first, under "Week of …" headings; a row opens the workout. */
@AndroidEntryPoint
public class AllWorkoutsFragment extends Fragment {

    @Inject FitnessRepository fitness;

    @Nullable private FragmentAllWorkoutsBinding binding;
    private List<Workout> workouts = new ArrayList<>();
    private List<WorkoutSet> sets = new ArrayList<>();
    private final Rows rows = new Rows();

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.drillDown(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentAllWorkoutsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        FragmentAllWorkoutsBinding b = binding;
        if (b == null) return;
        FitnessPage.header(this, b.header, getString(R.string.fitness_all_title));
        int top = ((ViewGroup.MarginLayoutParams) b.header.getRoot().getLayoutParams()).topMargin;
        int bottom = b.listAll.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(b.getRoot(), (v, insets) -> {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) b.header.getRoot().getLayoutParams();
            lp.topMargin = top + insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            b.header.getRoot().setLayoutParams(lp);
            b.listAll.setPadding(b.listAll.getPaddingLeft(), 0, b.listAll.getPaddingRight(),
                    bottom + insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom);
            return insets;
        });
        b.listAll.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.listAll.setAdapter(rows);
        fitness.workouts().observe(getViewLifecycleOwner(), list -> {
            workouts = list != null ? list : new ArrayList<>();
            rebuild();
        });
        fitness.allSets().observe(getViewLifecycleOwner(), list -> {
            sets = list != null ? list : new ArrayList<>();
            rebuild();
        });
    }

    private void rebuild() {
        Map<String, Integer> count = new HashMap<>();
        for (WorkoutSet s : sets) if (s.counts()) count.merge(s.workoutId, 1, Integer::sum);
        List<Object> items = new ArrayList<>();
        LocalDate week = null;
        DateTimeFormatter f = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM);
        for (Workout w : workouts) {
            if (w.isGoing()) continue;
            LocalDate start = WeekGoal.weekStart(FitnessFormat.day(w.startedAt));
            if (!start.equals(week)) {
                week = start;
                items.add(getString(R.string.fitness_week_of, start.format(f)));
            }
            items.add(new Row(w, count.getOrDefault(w.id, 0)));
        }
        rows.set(items);
    }

    private record Row(Workout workout, int sets) {
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (binding != null) binding.listAll.setAdapter(null);
        binding = null;
    }

    private final class Rows extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private List<Object> items = new ArrayList<>();

        @SuppressWarnings("NotifyDataSetChanged") // the whole list is rebuilt from the database
        void set(List<Object> items) {
            this.items = items;
            notifyDataSetChanged();
        }

        @Override
        public int getItemViewType(int position) {
            return items.get(position) instanceof String ? 0 : 1;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            View v = type == 0
                    ? LayoutInflater.from(parent.getContext()).inflate(R.layout.item_section_label, parent, false)
                    : new android.widget.FrameLayout(parent.getContext());
            if (type == 1) v.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerView.ViewHolder(v) { };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int position) {
            Object item = items.get(position);
            if (item instanceof String label) {
                ((TextView) h.itemView).setText(label);
                return;
            }
            Row r = (Row) item;
            ViewGroup cell = (ViewGroup) h.itemView;
            cell.removeAllViews();
            cell.addView(FitnessFragment.workoutRow(LayoutInflater.from(cell.getContext()), cell, r.workout(), r.sets(), v -> {
                Bundle args = new Bundle();
                args.putString("workoutId", r.workout().id);
                NavHostFragment.findNavController(AllWorkoutsFragment.this).navigate(R.id.workoutDetailFragment, args);
            }));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }
}
