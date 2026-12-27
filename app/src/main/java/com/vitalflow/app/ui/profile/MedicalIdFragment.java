package com.vitalflow.app.ui.profile;

import com.vitalflow.app.data.people.Person;
import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.chip.Chip;
import com.google.android.material.snackbar.Snackbar;
import com.vitalflow.app.R;
import com.vitalflow.app.ai.safety.EmergencyContacts;
import com.vitalflow.app.data.account.MedicalId;
import com.vitalflow.app.data.repository.MedicationRepository;
import com.vitalflow.app.databinding.FragmentMedicalIdBinding;
import com.vitalflow.app.databinding.ItemEmergencyContactBinding;
import com.vitalflow.app.ui.lumen.ChoiceChips;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.ui.main.TabSwitcher;
import com.vitalflow.app.ui.safety.MedicalIdNotification;
import com.vitalflow.app.ui.safety.MedicalIdText;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * Medical ID (docs/design/lumen-v5-family-emergency-fitness.html), from Settings › Emergency: up
 * to three emergency contacts, blood type, allergies, conditions, current medicines from Meds, and
 * whether it shows on the lock screen. Everything saves as it's changed.
 */
@AndroidEntryPoint
public class MedicalIdFragment extends Fragment {

    @Inject MedicationRepository medications;
    @Nullable private FragmentMedicalIdBinding binding;
    private ActivityResultLauncher<String> notificationPermission;

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        Motion.drillDown(this);
        notificationPermission = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            setLockScreen(granted);
            if (!granted && binding != null) {
                Snackbar.make(binding.getRoot(), R.string.medical_id_lock_needs_notifications, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentMedicalIdBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        FragmentMedicalIdBinding b = binding;
        if (b == null) return;
        fitSystemBars(b);
        b.btnMedicalIdBack.setOnClickListener(v -> requireActivity().getOnBackPressedDispatcher().onBackPressed());
        b.btnAddContact.setOnClickListener(v -> openContact(-1));
        getChildFragmentManager().setFragmentResultListener(EmergencyContactSheet.RESULT, getViewLifecycleOwner(),
                (key, result) -> {
                    showContacts();
                    changed();
                });

        MedicalId id = MedicalId.load(requireContext());
        bindBloodTypes(b, id);
        if (state == null) {
            b.etAllergies.setText(id.allergies());
            b.etConditions.setText(id.conditions());
        }
        saveOnEdit(b.etAllergies, (card, text) -> card.withAllergies(text));
        saveOnEdit(b.etConditions, (card, text) -> card.withConditions(text));

        medications.allOf(Person.YOU).observe(getViewLifecycleOwner(), meds -> {
            if (binding == null) return;
            List<String> names = MedicalIdText.currentMedicines(meds, LocalDate.now());
            binding.tvMedicines.setText(names.isEmpty() ? getString(R.string.medical_id_medicines_none) : String.join(" · ", names));
        });
        // Medicines are edited in Meds; the row opens it.
        b.rowMedicines.setOnClickListener(v -> TabSwitcher.open(this, R.id.medsFragment));

        b.switchLockScreen.setChecked(MedicalId.onLockScreen(requireContext()) && canNotify());
        SwitchRow.bind(b.rowLockScreen, b.switchLockScreen);
        b.switchLockScreen.setOnCheckedChangeListener((button, on) -> {
            if (on && !canNotify()) {
                askToNotify();
                return;
            }
            setLockScreen(on);
        });
        showContacts();
    }

    // ---------------------------------------------------------------- contacts

    private void showContacts() {
        FragmentMedicalIdBinding b = binding;
        if (b == null) return;
        MedicalId id = MedicalId.load(requireContext());
        b.listContacts.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < id.contacts().size(); i++) {
            MedicalId.Contact c = id.contacts().get(i);
            ItemEmergencyContactBinding row = ItemEmergencyContactBinding.inflate(inflater, b.listContacts, false);
            row.tvContactInitial.setText(c.name().isEmpty() ? "" : c.name().substring(0, 1).toUpperCase(Locale.getDefault()));
            row.tvContactName.setText(c.name());
            row.tvContactLine.setText(getString(R.string.medical_id_contact_line,
                    getString(EmergencyContactSheet.relationLabel(c.relation())), c.phone()));
            row.btnCallContact.setContentDescription(getString(R.string.medical_id_call, c.name()));
            row.btnCallContact.setOnClickListener(v -> dial(c.phone()));
            int index = i;
            // A line between contacts only, not under the heading.
            if (i == 0) row.getRoot().setBackground(null);
            row.getRoot().setContentDescription(getString(R.string.medical_id_edit_contact, c.name()));
            row.getRoot().setOnClickListener(v -> openContact(index));
            b.listContacts.addView(row.getRoot());
        }
        b.tvContactsEmpty.setVisibility(id.contacts().isEmpty() ? View.VISIBLE : View.GONE);
        b.btnAddContact.setVisibility(id.canAddContact() ? View.VISIBLE : View.GONE);
    }

    private void openContact(int index) {
        if (getChildFragmentManager().findFragmentByTag(EmergencyContactSheet.TAG) != null) return;
        EmergencyContactSheet.newInstance(index).show(getChildFragmentManager(), EmergencyContactSheet.TAG);
    }

    private void dial(String phone) {
        try {
            startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse(EmergencyContacts.dialUri(phone))));
        } catch (ActivityNotFoundException e) {
            if (binding != null) {
                Snackbar.make(binding.getRoot(), getString(R.string.emergency_call_from_phone, phone), Snackbar.LENGTH_LONG).show();
            }
        }
    }

    // ---------------------------------------------------------------- facts

    private void bindBloodTypes(FragmentMedicalIdBinding b, MedicalId id) {
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        b.chipGroupBlood.removeAllViews();
        for (String type : MedicalId.BLOOD_TYPES) {
            Chip chip = (Chip) inflater.inflate(R.layout.item_choice_chip, b.chipGroupBlood, false);
            chip.setId(View.generateViewId());
            chip.setTag(type);
            chip.setText(type);
            chip.setTextDirection(View.TEXT_DIRECTION_LTR);
            ChoiceChips.tint(chip, R.color.lumen_wash_rose);
            chip.setChecked(type.equals(id.bloodType()));
            b.chipGroupBlood.addView(chip);
        }
        // Tapping the chosen one again clears it ("don't know").
        b.chipGroupBlood.setOnCheckedStateChangeListener((group, ids) -> {
            View checked = ids.isEmpty() ? null : group.findViewById(ids.get(0));
            String type = checked != null ? String.valueOf(checked.getTag()) : "";
            MedicalId.save(requireContext(), MedicalId.load(requireContext()).withBloodType(type));
            changed();
        });
    }

    private interface Edit {
        MedicalId apply(MedicalId card, String text);
    }

    private void saveOnEdit(EditText field, Edit edit) {
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                MedicalId.save(requireContext(), edit.apply(MedicalId.load(requireContext()), s.toString()));
            }
        });
        // The lock-screen card follows once the person moves on, not on every letter.
        field.setOnFocusChangeListener((v, focused) -> {
            if (!focused) changed();
        });
    }

    // ---------------------------------------------------------------- lock screen

    /** Only reached on Android 13 and later (earlier phones can always notify). */
    @SuppressLint("InlinedApi")
    private void askToNotify() {
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
    }

    private boolean canNotify() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void setLockScreen(boolean on) {
        MedicalId.setOnLockScreen(requireContext(), on);
        if (binding != null && binding.switchLockScreen.isChecked() != on) binding.switchLockScreen.setChecked(on);
        changed();
    }

    /** The lock-screen card and Settings' row follow every change. */
    private void changed() {
        MedicalIdNotification.refresh(requireContext());
    }

    @Override
    public void onPause() {
        super.onPause();
        // Leaving while typing: the card still gets the last words.
        changed();
    }

    private void fitSystemBars(FragmentMedicalIdBinding b) {
        View content = b.medicalIdContent;
        int top = content.getPaddingTop(), bottom = content.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(b.getRoot(), (v, insets) -> {
            content.setPadding(content.getPaddingLeft(), top + insets.getInsets(WindowInsetsCompat.Type.statusBars()).top,
                    content.getPaddingRight(), bottom + insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
                            + insets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
            return insets;
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
