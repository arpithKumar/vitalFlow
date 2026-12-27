package com.vitalflow.app.ui.people;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.R;
import com.vitalflow.app.data.people.PeopleRepository;
import com.vitalflow.app.data.people.Person;
import com.vitalflow.app.databinding.BottomSheetPersonBinding;
import com.vitalflow.app.ui.lumen.ChoiceChips;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.UiUtils;

import java.time.Year;
import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Add or edit a family member (docs/design/lumen-v5-family-emergency-fitness.html part 2). A new
 * person is followed by {@link PersonAddedSheet}. Closes by ✕, Back, a swipe down or a tap outside.
 */
@AndroidEntryPoint
public class PersonSheet extends BottomSheetDialogFragment {

    public static final String TAG = "PersonSheet";
    private static final String ARG_ID = "id";

    @Inject PeopleRepository people;

    @Nullable private BottomSheetPersonBinding binding;
    @Nullable private Person editing;
    private final CompositeDisposable disposables = new CompositeDisposable();

    /** @param personId the person to edit, or null to add someone */
    public static PersonSheet newInstance(@Nullable String personId) {
        PersonSheet sheet = new PersonSheet();
        Bundle args = new Bundle();
        args.putString(ARG_ID, personId);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = BottomSheetPersonBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        BottomSheetPersonBinding b = binding;
        if (b == null) return;
        String id = requireArguments().getString(ARG_ID);
        b.btnCloseSheet.setOnClickListener(v -> dismiss());
        if (id == null) {
            build(b, null, state);
            return;
        }
        disposables.add(people.peopleOnce()
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(list -> {
                    for (Person p : list) if (p.id.equals(id)) editing = p;
                    if (editing == null) dismiss();
                    else if (binding != null) build(binding, editing, state);
                }, e -> AppLog.error(TAG, "People not read", e)));
    }

    private void build(BottomSheetPersonBinding b, @Nullable Person person, @Nullable Bundle state) {
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        String relation = person != null ? person.relation : "Parent";
        for (int i = 0; i < Person.RELATIONS.size(); i++) {
            Chip chip = chip(inflater, b.chipGroupRelation, Person.RELATIONS.get(i), PersonLook.RELATION_LABELS.get(i));
            if (state == null && relation.equals(Person.RELATIONS.get(i))) chip.setChecked(true);
        }
        String hue = person != null ? person.hue : nextFreeHue();
        for (int i = 0; i < Person.HUES.size(); i++) {
            String h = Person.HUES.get(i);
            Chip chip = chip(inflater, b.chipGroupColour, h, PersonLook.HUE_LABELS.get(i));
            chip.setChipIconResource(R.drawable.bg_lumen_circle);
            chip.setChipIconTint(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), PersonLook.hue(h))));
            chip.setChipIconVisible(true);
            if (state == null && hue.equals(h)) chip.setChecked(true);
        }
        for (int i = 0; i < Person.AREAS.size(); i++) {
            String area = Person.AREAS.get(i);
            Chip chip = chip(inflater, b.chipGroupTrack, area, PersonLook.AREA_LABELS.get(i));
            boolean on = person != null ? person.tracks(area) : Person.DEFAULT_TRACKS.contains(area);
            if (state == null) chip.setChecked(on);
        }
        b.chipGroupColour.setOnCheckedStateChangeListener((g, ids) -> tintHeader(b));
        if (person != null && state == null) {
            b.etPersonName.setText(person.name);
            if (person.birthYear > 0) b.etBirthYear.setText(String.valueOf(person.birthYear));
        }
        b.tvSheetTitle.setText(person != null ? getString(R.string.person_edit_title, person.firstName())
                : getString(R.string.person_add_title));
        b.btnRemovePerson.setVisibility(person != null ? View.VISIBLE : View.GONE);
        b.btnRemovePerson.setOnClickListener(v -> confirmRemove());
        b.etPersonName.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                b.tilPersonName.setError(null);
                namesChanged(b);
            }
        });
        b.btnSavePerson.setOnClickListener(v -> save(b));
        namesChanged(b);
        tintHeader(b);
    }

    private Chip chip(LayoutInflater inflater, ViewGroup group, String stored, int label) {
        Chip chip = (Chip) inflater.inflate(R.layout.item_choice_chip, group, false);
        chip.setId(View.generateViewId());
        chip.setTag(stored);
        chip.setText(label);
        ChoiceChips.tint(chip, R.color.lumen_wash_rose);
        group.addView(chip);
        return chip;
    }

    /** "Track for Kiara" and "Add Kiara" follow the name as it's typed. */
    private void namesChanged(BottomSheetPersonBinding b) {
        String first = firstName(text(b.etPersonName.getText()));
        b.tvTrackLabel.setText(first.isEmpty() ? getString(R.string.person_track_them)
                : getString(R.string.person_track, first));
        if (editing != null) b.btnSavePerson.setText(R.string.person_save);
        else b.btnSavePerson.setText(first.isEmpty() ? getString(R.string.person_add_plain)
                : getString(R.string.person_add_named, first));
    }

    private void tintHeader(BottomSheetPersonBinding b) {
        String hue = checkedTag(b.chipGroupColour, "rose");
        b.imgSheetIcon.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), PersonLook.wash(hue))));
        b.imgSheetIcon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), PersonLook.hue(hue))));
    }

    private void save(BottomSheetPersonBinding b) {
        String name = text(b.etPersonName.getText());
        if (name.isEmpty()) {
            b.tilPersonName.setError(getString(R.string.person_need_name));
            return;
        }
        String yearText = text(b.etBirthYear.getText());
        int year = 0;
        if (!yearText.isEmpty()) {
            try {
                year = Integer.parseInt(yearText);
            } catch (NumberFormatException e) {
                year = -1;
            }
            if (year < 1900 || year > Year.now().getValue()) {
                b.tilBirthYear.setError(getString(R.string.person_birth_year_range));
                return;
            }
        }
        b.tilBirthYear.setError(null);
        List<String> tracks = new ArrayList<>();
        for (int i = 0; i < b.chipGroupTrack.getChildCount(); i++) {
            Chip chip = (Chip) b.chipGroupTrack.getChildAt(i);
            if (chip.isChecked()) tracks.add(String.valueOf(chip.getTag()));
        }
        String relation = checkedTag(b.chipGroupRelation, "Other");
        String hue = checkedTag(b.chipGroupColour, "rose");
        boolean isNew = editing == null;
        Person person;
        if (editing != null) {
            person = new Person(editing.id, name, relation, year, hue);
            person.createdAt = editing.createdAt;
            person.waterGoalMl = editing.waterGoalMl;
        } else {
            person = Person.create(name, relation, year, hue);
        }
        person.tracks = String.join(",", tracks);
        b.btnSavePerson.setEnabled(false);
        androidx.fragment.app.FragmentManager fm = getParentFragmentManager();
        disposables.add(people.save(person)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    dismissAllowingStateLoss();
                    if (isNew && !fm.isStateSaved()) {
                        PersonAddedSheet.newInstance(person.id, person.firstName(), person.tracks)
                                .show(fm, PersonAddedSheet.TAG);
                    }
                }, e -> {
                    AppLog.error(TAG, "Person not saved", e);
                    if (binding != null) binding.btnSavePerson.setEnabled(true);
                }));
    }

    private void confirmRemove() {
        Person person = editing;
        if (person == null) return;
        new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_VitalFlow_Dialog)
                .setTitle(getString(R.string.person_remove_title, person.firstName()))
                .setMessage(getString(R.string.person_remove_body, person.firstName()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.person_remove_confirm, (d, w) -> remove(person))
                .show();
    }

    private void remove(Person person) {
        android.content.Context app = requireContext().getApplicationContext();
        dismissAllowingStateLoss();
        // Not tied to the sheet: once started, removing a person always finishes.
        io.reactivex.rxjava3.disposables.Disposable unused = people.remove(person)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> android.widget.Toast.makeText(app,
                                app.getString(R.string.person_removed, person.firstName()),
                                android.widget.Toast.LENGTH_SHORT).show(),
                        e -> AppLog.error(TAG, "Person not removed", e));
    }

    /** A colour nobody uses yet, so people are told apart at a glance. */
    private String nextFreeHue() {
        List<Person> list = people.people().getValue();
        for (String hue : Person.HUES) {
            boolean used = false;
            if (list != null) for (Person p : list) used |= p.hue.equals(hue);
            if (!used) return hue;
        }
        return Person.HUES.get(0);
    }

    private static String checkedTag(com.google.android.material.chip.ChipGroup group, String fallback) {
        View checked = group.findViewById(group.getCheckedChipId());
        return checked != null ? String.valueOf(checked.getTag()) : fallback;
    }

    private static String firstName(String name) {
        int space = name.indexOf(' ');
        return space < 0 ? name : name.substring(0, space);
    }

    private static String text(@Nullable Editable e) {
        return e == null ? "" : e.toString().trim();
    }

    @Override
    public void onDestroyView() {
        disposables.clear();
        binding = null;
        super.onDestroyView();
    }
}
