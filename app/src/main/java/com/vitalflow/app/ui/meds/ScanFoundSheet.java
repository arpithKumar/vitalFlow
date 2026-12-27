package com.vitalflow.app.ui.meds;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.vitalflow.app.R;
import com.vitalflow.app.data.people.PeopleRepository;
import com.vitalflow.app.data.people.Person;
import com.vitalflow.app.data.repository.GeminiRepository.PrescriptionResult;
import com.vitalflow.app.databinding.BottomSheetScanFoundBinding;
import com.vitalflow.app.utils.UiUtils;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.inject.Inject;

/**
 * "Found 3 medicines": every medicine the AI read from one prescription photo, each with a tick
 * box. "Add" opens the New medication sheet for each chosen one in turn, so each is checked before
 * it's saved. Closes by ✕, Back, a swipe down or a tap outside.
 */
@dagger.hilt.android.AndroidEntryPoint
public class ScanFoundSheet extends BottomSheetDialogFragment {

    @Inject
    PeopleRepository people;

    private static final String TAG = "ScanFound";
    private static final String ARG_FOUND = "found";
    private static final String ARG_URI = "uri";
    private static final String KEY_CHECKED = "checked";
    private static final Type LIST = new TypeToken<List<PrescriptionResult>>() {
    }.getType();

    private BottomSheetScanFoundBinding binding;
    private List<PrescriptionResult> found = new ArrayList<>();
    private boolean[] checked;

    static void show(FragmentManager fragmentManager, List<PrescriptionResult> found, String prescriptionUri) {
        if (fragmentManager.isStateSaved() || fragmentManager.findFragmentByTag(TAG) != null)
            return;
        ScanFoundSheet sheet = new ScanFoundSheet();
        Bundle args = new Bundle();
        args.putString(ARG_FOUND, new Gson().toJson(found, LIST));
        args.putString(ARG_URI, prescriptionUri);
        sheet.setArguments(args);
        sheet.show(fragmentManager, TAG);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
        List<PrescriptionResult> parsed = new Gson().fromJson(requireArguments().getString(ARG_FOUND), LIST);
        if (parsed != null) found = parsed;
        checked = savedInstanceState != null ? savedInstanceState.getBooleanArray(KEY_CHECKED) : null;
        if (checked == null || checked.length != found.size()) {
            checked = new boolean[found.size()];
            Arrays.fill(checked, true);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = BottomSheetScanFoundBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // Whose prescription it is: the person shown when the scan started ("Found 2 medicines for Mum").
        Person shown = people.shownNow();
        binding.tvFoundTitle.setText(shown != null
                ? getResources().getQuantityString(R.plurals.scan_found_title_for, found.size(), found.size(), shown.firstName())
                : getResources().getQuantityString(R.plurals.scan_found_title, found.size(), found.size()));
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        binding.btnFoundCancel.setOnClickListener(v -> dismiss());
        for (int i = 0; i < found.size(); i++) {
            int index = i;
            MaterialCheckBox box = new MaterialCheckBox(requireContext());
            box.setText(label(found.get(i)));
            box.setChecked(checked[i]);
            box.setTextAppearance(R.style.TextAppearance_VitalFlow_Body);
            box.setOnCheckedChangeListener((b, isChecked) -> {
                checked[index] = isChecked;
                showAddButton();
            });
            binding.listFound.addView(box);
        }
        showAddButton();
        binding.btnFoundAdd.setOnClickListener(v -> {
            List<PrescriptionResult> chosen = new ArrayList<>();
            for (int i = 0; i < found.size(); i++) if (checked[i]) chosen.add(found.get(i));
            if (chosen.isEmpty()) return;
            FragmentManager fragmentManager = getParentFragmentManager();
            String uri = requireArguments().getString(ARG_URI);
            dismiss();
            // The first New medication sheet, once this one has gone.
            new Handler(Looper.getMainLooper()).post(() -> AddMedBottomSheet.showScanned(fragmentManager, chosen, 0, uri));
        });
    }

    private void showAddButton() {
        int n = 0;
        for (boolean c : checked) if (c) n++;
        binding.btnFoundAdd.setEnabled(n > 0);
        binding.btnFoundAdd.setText(getResources().getQuantityString(R.plurals.scan_found_add, Math.max(n, 1), Math.max(n, 1)));
    }

    /**
     * "Metformin" over "500 mg · Pill · 2 a day".
     */
    private CharSequence label(PrescriptionResult m) {
        String dosage = m.dosage == null || m.dosage.trim().isEmpty() ? "–" : m.dosage.trim();
        String detail = getString(R.string.scan_found_detail, dosage, getString(MedForm.of(m.type).label),
                Math.max(1, m.frequency));
        return m.name.trim() + "\n" + detail;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBooleanArray(KEY_CHECKED, checked);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
