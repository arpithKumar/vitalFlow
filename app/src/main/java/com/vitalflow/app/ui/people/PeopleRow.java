package com.vitalflow.app.ui.people;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;

import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.vitalflow.app.R;
import com.vitalflow.app.data.people.CurrentPerson;
import com.vitalflow.app.data.people.PeopleRepository;
import com.vitalflow.app.data.people.Person;
import com.vitalflow.app.ui.lumen.ChoiceChips;

import java.util.ArrayList;
import java.util.List;

/**
 * Home's people row (You, Mum, Kiara, +): tap one to show their data on every tab. Shown only once
 * someone is added, so Home is unchanged for everyone else.
 */
public final class PeopleRow {

    private final Fragment fragment;
    private final View scroll;
    private final ChipGroup group;
    private final CurrentPerson current;
    private List<Person> people = new ArrayList<>();
    private String shownId = Person.YOU;

    public PeopleRow(Fragment fragment, View scroll, ChipGroup group, PeopleRepository repository, CurrentPerson current) {
        this.fragment = fragment;
        this.scroll = scroll;
        this.group = group;
        this.current = current;
        repository.people().observe(fragment.getViewLifecycleOwner(), list -> {
            people = list;
            draw();
        });
        current.id().observe(fragment.getViewLifecycleOwner(), id -> {
            shownId = id;
            draw();
        });
    }

    private void draw() {
        scroll.setVisibility(people.isEmpty() ? View.GONE : View.VISIBLE);
        group.removeAllViews();
        if (people.isEmpty()) return;
        LayoutInflater inflater = LayoutInflater.from(group.getContext());
        add(inflater, Person.YOU, fragment.getString(R.string.family_you), com.vitalflow.app.ui.people.PersonLook.YOU);
        for (Person p : people) add(inflater, p.id, p.firstName(), p.hue);
        Chip plus = (Chip) inflater.inflate(R.layout.item_choice_chip, group, false);
        plus.setCheckable(false);
        plus.setText(R.string.people_row_add);
        plus.setChipIconResource(R.drawable.ic_tb_user_plus);
        plus.setChipIconVisible(true);
        plus.setChipIconTint(ColorStateList.valueOf(ContextCompat.getColor(group.getContext(), R.color.lumen_ink)));
        plus.setOnClickListener(v -> PersonSheet.newInstance(null).show(fragment.getChildFragmentManager(), PersonSheet.TAG));
        group.addView(plus);
    }

    private void add(LayoutInflater inflater, String id, String name, String hue) {
        Context context = group.getContext();
        Chip chip = (Chip) inflater.inflate(R.layout.item_choice_chip, group, false);
        chip.setText(name);
        ChoiceChips.tint(chip, PersonLook.wash(hue));
        chip.setChipIconResource(R.drawable.bg_lumen_circle);
        chip.setChipIconTint(ColorStateList.valueOf(ContextCompat.getColor(context, PersonLook.hue(hue))));
        chip.setChipIconVisible(true);
        chip.setChecked(id.equals(shownId));
        chip.setContentDescription(fragment.getString(R.string.people_row_switch, name));
        chip.setOnClickListener(v -> {
            current.set(id);
            chip.setChecked(true); // a tap on the shown person keeps it chosen
        });
        group.addView(chip);
    }
}
