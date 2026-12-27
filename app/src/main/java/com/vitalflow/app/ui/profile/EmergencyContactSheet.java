package com.vitalflow.app.ui.profile;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.text.Editable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.chip.Chip;
import com.vitalflow.app.R;
import com.vitalflow.app.data.account.MedicalId;
import com.vitalflow.app.databinding.BottomSheetEmergencyContactBinding;
import com.vitalflow.app.ui.lumen.ChoiceChips;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.UiUtils;

import java.util.List;

/**
 * Add or edit one emergency contact (docs/design/lumen-v5-family-emergency-fitness.html). "Choose
 * from contacts" opens the phone's contact picker for phone numbers: the picked row only is shared
 * with the app, so no contacts permission is needed. Saves straight into the Medical ID and tells
 * the page by {@link #RESULT}. Closes by ✕, Back, a swipe down or a tap outside.
 */
public class EmergencyContactSheet extends BottomSheetDialogFragment {

    public static final String TAG = "EmergencyContact";
    public static final String RESULT = "emergency_contact_changed";
    private static final String ARG_INDEX = "index";

    /** Relation names as stored, with their labels, same order as {@link MedicalId#RELATIONS}. */
    private static final List<Integer> RELATION_LABELS = List.of(R.string.relation_parent, R.string.relation_partner,
            R.string.relation_sibling, R.string.relation_child, R.string.relation_friend, R.string.relation_other);

    @Nullable private BottomSheetEmergencyContactBinding binding;
    private int index = -1;
    private ActivityResultLauncher<Intent> pickContact;

    /** @param index the contact to edit, or -1 for a new one */
    public static EmergencyContactSheet newInstance(int index) {
        EmergencyContactSheet sheet = new EmergencyContactSheet();
        Bundle args = new Bundle();
        args.putInt(ARG_INDEX, index);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        index = requireArguments().getInt(ARG_INDEX, -1);
        pickContact = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            Uri uri = result.getData() != null ? result.getData().getData() : null;
            if (result.getResultCode() == Activity.RESULT_OK && uri != null) fillFrom(uri);
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = BottomSheetEmergencyContactBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        BottomSheetEmergencyContactBinding b = binding;
        if (b == null) return;
        MedicalId id = MedicalId.load(requireContext());
        if (index >= id.contacts().size()) index = -1;
        MedicalId.Contact editing = index >= 0 ? id.contacts().get(index) : null;

        for (int i = 0; i < MedicalId.RELATIONS.size(); i++) {
            Chip chip = (Chip) inflater().inflate(R.layout.item_choice_chip, b.chipGroupRelation, false);
            chip.setId(View.generateViewId());
            chip.setTag(MedicalId.RELATIONS.get(i));
            chip.setText(RELATION_LABELS.get(i));
            ChoiceChips.tint(chip, R.color.lumen_wash_rose);
            b.chipGroupRelation.addView(chip);
            String relation = editing != null ? editing.relation() : "Other";
            if (state == null && relation.equals(MedicalId.RELATIONS.get(i))) chip.setChecked(true);
        }
        if (state == null && editing != null) {
            b.etContactName.setText(editing.name());
            b.etContactPhone.setText(editing.phone());
        }

        b.btnCloseSheet.setOnClickListener(v -> dismiss());
        b.btnPickContact.setOnClickListener(v -> {
            try {
                pickContact.launch(new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI));
            } catch (ActivityNotFoundException e) {
                b.btnPickContact.setEnabled(false);
            }
        });
        b.btnRemoveContact.setVisibility(editing != null ? View.VISIBLE : View.GONE);
        b.btnRemoveContact.setOnClickListener(v -> {
            MedicalId.save(requireContext(), MedicalId.load(requireContext()).withoutContactAt(index));
            done();
        });
        b.btnSaveContact.setOnClickListener(v -> save(b));
    }

    private void save(BottomSheetEmergencyContactBinding b) {
        String name = text(b.etContactName.getText());
        String phone = text(b.etContactPhone.getText());
        b.tilContactName.setError(name.isEmpty() ? getString(R.string.emergency_contact_need_name) : null);
        b.tilContactPhone.setError(phone.isEmpty() ? getString(R.string.emergency_contact_need_phone) : null);
        if (name.isEmpty() || phone.isEmpty()) return;
        View checked = b.chipGroupRelation.findViewById(b.chipGroupRelation.getCheckedChipId());
        String relation = checked != null ? String.valueOf(checked.getTag()) : "Other";
        MedicalId.Contact contact = new MedicalId.Contact(name, phone, relation);
        MedicalId id = MedicalId.load(requireContext());
        MedicalId.save(requireContext(), index >= 0 ? id.withContactAt(index, contact) : id.withContact(contact));
        done();
    }

    private void done() {
        getParentFragmentManager().setFragmentResult(RESULT, new Bundle());
        dismiss();
    }

    /** Name and number of the picked row; the picker grants access to that row only. */
    private void fillFrom(Uri uri) {
        BottomSheetEmergencyContactBinding b = binding;
        if (b == null) return;
        String[] columns = {ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER};
        try (Cursor c = requireContext().getContentResolver().query(uri, columns, null, null, null)) {
            if (c == null || !c.moveToFirst()) return;
            String name = c.getString(0), number = c.getString(1);
            if (number == null || number.isBlank()) {
                b.tilContactPhone.setError(getString(R.string.emergency_contact_no_number));
                return;
            }
            if (name != null) b.etContactName.setText(name);
            b.etContactPhone.setText(number);
            b.tilContactName.setError(null);
            b.tilContactPhone.setError(null);
        } catch (SecurityException | IllegalArgumentException e) {
            AppLog.warn(TAG, "Picked contact could not be read", e);
        }
    }

    private LayoutInflater inflater() {
        return LayoutInflater.from(requireContext());
    }

    private static String text(@Nullable Editable e) {
        return e == null ? "" : e.toString().trim();
    }

    /** The label for a stored relation name. */
    @StringRes
    public static int relationLabel(String relation) {
        int i = MedicalId.RELATIONS.indexOf(relation);
        return RELATION_LABELS.get(i < 0 ? RELATION_LABELS.size() - 1 : i);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
