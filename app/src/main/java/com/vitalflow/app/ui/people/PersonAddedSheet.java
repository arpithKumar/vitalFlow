package com.vitalflow.app.ui.people;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.R;
import com.vitalflow.app.data.people.CurrentPerson;
import com.vitalflow.app.databinding.BottomSheetPersonAddedBinding;
import com.vitalflow.app.ui.main.TabSwitcher;
import com.vitalflow.app.utils.UiUtils;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * "Mum is added": switches the app to the new person and opens her first medicine or reading
 * (docs/design/lumen-v5-family-emergency-fitness.html part 2, way 1). Closes by ✕, Back, a swipe
 * down or a tap outside.
 */
@AndroidEntryPoint
public class PersonAddedSheet extends BottomSheetDialogFragment {

    public static final String TAG = "PersonAdded";
    private static final String ARG_ID = "id";
    private static final String ARG_NAME = "name";
    private static final String ARG_TRACKS = "tracks";

    @Inject CurrentPerson current;

    public static PersonAddedSheet newInstance(String id, String firstName, String tracks) {
        PersonAddedSheet sheet = new PersonAddedSheet();
        Bundle args = new Bundle();
        args.putString(ARG_ID, id);
        args.putString(ARG_NAME, firstName);
        args.putString(ARG_TRACKS, tracks);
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
        BottomSheetPersonAddedBinding b = BottomSheetPersonAddedBinding.inflate(inflater, container, false);
        Bundle args = requireArguments();
        String name = args.getString(ARG_NAME, "");
        String tracks = args.getString(ARG_TRACKS, "");
        b.tvSheetTitle.setText(getString(R.string.person_added_title, name));
        b.btnFirstMedicine.setText(getString(R.string.person_added_medicine, name));
        b.btnFirstMedicine.setVisibility(tracks.contains("Medicines") ? View.VISIBLE : View.GONE);
        b.btnFirstReading.setVisibility(tracks.contains("Readings") ? View.VISIBLE : View.GONE);
        b.btnFirstMedicine.setOnClickListener(v -> openAs(R.id.medsFragment));
        b.btnFirstReading.setOnClickListener(v -> openAs(R.id.vitalsFragment));
        b.btnScanPrescription.setText(getString(R.string.person_added_scan, name));
        b.btnScanPrescription.setVisibility(tracks.contains("Medicines") ? View.VISIBLE : View.GONE);
        b.btnScanPrescription.setOnClickListener(v -> openAs(R.id.medsFragment, true));
        b.btnLater.setOnClickListener(v -> dismiss());
        b.btnCloseSheet.setOnClickListener(v -> dismiss());
        return b.getRoot();
    }

    /** Shows the new person on every tab, then opens the tab's main action for them. */
    private void openAs(@IdRes int tab) {
        openAs(tab, false);
    }

    private void openAs(@IdRes int tab, boolean secondary) {
        current.set(requireArguments().getString(ARG_ID));
        androidx.fragment.app.FragmentActivity activity = requireActivity();
        dismiss();
        if (activity instanceof TabSwitcher) ((TabSwitcher) activity).openTabAndAct(tab, secondary);
    }
}
