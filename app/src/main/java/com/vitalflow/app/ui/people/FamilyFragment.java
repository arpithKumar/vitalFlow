package com.vitalflow.app.ui.people;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.vitalflow.app.R;
import com.vitalflow.app.data.people.PeopleRepository;
import com.vitalflow.app.data.people.Person;
import com.vitalflow.app.databinding.FragmentFamilyBinding;
import com.vitalflow.app.databinding.ItemFamilyPersonBinding;
import com.vitalflow.app.ui.lumen.Motion;

import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/** Settings › Family: the people you look after on this phone. Tap one to edit, or add someone. */
@AndroidEntryPoint
public class FamilyFragment extends Fragment {

    @Inject PeopleRepository people;

    @Nullable private FragmentFamilyBinding binding;

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        Motion.drillDown(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentFamilyBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        FragmentFamilyBinding b = binding;
        if (b == null) return;
        View content = b.familyContent;
        int top = content.getPaddingTop(), bottom = content.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(b.getRoot(), (v, insets) -> {
            content.setPadding(content.getPaddingLeft(), top + insets.getInsets(WindowInsetsCompat.Type.statusBars()).top,
                    content.getPaddingRight(), bottom + insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom);
            return insets;
        });
        b.btnFamilyBack.setOnClickListener(v -> NavHostFragment.findNavController(this).navigateUp());
        b.btnAddPerson.setOnClickListener(v -> PersonSheet.newInstance(null).show(getChildFragmentManager(), PersonSheet.TAG));
        people.people().observe(getViewLifecycleOwner(), this::show);
    }

    private void show(List<Person> list) {
        FragmentFamilyBinding b = binding;
        if (b == null) return;
        b.peopleList.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < list.size(); i++) {
            Person p = list.get(i);
            ItemFamilyPersonBinding row = ItemFamilyPersonBinding.inflate(inflater, b.peopleList, false);
            row.tvPersonInitial.setText(PersonLook.initial(p.name));
            row.tvPersonInitial.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), PersonLook.wash(p.hue))));
            row.tvPersonInitial.setTextColor(ContextCompat.getColor(requireContext(), PersonLook.hue(p.hue)));
            row.tvPersonName.setText(p.name);
            String relation = getString(PersonLook.relationLabel(p.relation));
            row.tvPersonLine.setText(p.birthYear > 0
                    ? getString(R.string.family_row_summary, relation, p.birthYear) : relation);
            if (i == 0) row.getRoot().setBackground(null); // no line under the intro
            row.getRoot().setOnClickListener(v -> PersonSheet.newInstance(p.id).show(getChildFragmentManager(), PersonSheet.TAG));
            b.peopleList.addView(row.getRoot());
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
