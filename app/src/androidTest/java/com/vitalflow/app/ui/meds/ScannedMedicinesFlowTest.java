package com.vitalflow.app.ui.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;
import com.vitalflow.app.MainActivity;
import com.vitalflow.app.R;
import com.vitalflow.app.data.repository.GeminiRepository.PrescriptionResult;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A prescription with two medicines (as the AI would return them): the list sheet, then a filled-in
 * New medication sheet for each, "1 of 2" first; a form behind "More" (Spray) shows selected beside
 * the common four. Nothing is saved. Needs the app signed in on the device.
 */
@RunWith(AndroidJUnit4.class)
public class ScannedMedicinesFlowTest {

    private static PrescriptionResult med(String name, String dosage, int frequency, String type) {
        PrescriptionResult m = new PrescriptionResult();
        m.name = name;
        m.dosage = dosage;
        m.frequency = frequency;
        m.type = type;
        return m;
    }

    private static final List<PrescriptionResult> FOUND = Arrays.asList(
            med("Metformin", "500 mg", 2, "Pill"), med("Fluticasone", "50 mcg", 1, "Spray"));

    @Test
    public void severalMedicines_listedThenFilledInOneByOne_formBehindMoreShowsSelected() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            SystemClock.sleep(4000);
            scenario.onActivity(a -> a.findViewById(R.id.medsFragment).performClick());
            SystemClock.sleep(1500);
            AtomicReference<FragmentManager> meds = new AtomicReference<>();
            scenario.onActivity(a -> {
                Fragment host = a.getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment);
                meds.set(host.getChildFragmentManager().getPrimaryNavigationFragment().getChildFragmentManager());
                ScanFoundSheet.show(meds.get(), FOUND, "file:///none.jpg");
            });
            SystemClock.sleep(1200);

            // The list: both ticked, "Add 2 medicines".
            AtomicReference<View> list = new AtomicReference<>();
            scenario.onActivity(a -> list.set(meds.get().findFragmentByTag("ScanFound").requireView()));
            TextView add = list.get().findViewById(R.id.btnFoundAdd);
            assertEquals("Add 2 medicines", add.getText().toString());
            scenario.onActivity(a -> add.performClick());
            SystemClock.sleep(1500);

            // First sheet: Metformin, "1 of 2", Save and next.
            View first = sheet(scenario, meds.get());
            assertEquals("Metformin", ((TextView) first.findViewById(R.id.etName)).getText().toString());
            assertTrue(((TextView) first.findViewById(R.id.tvScanHint)).getText().toString().startsWith("1 of 2"));
            assertEquals("Save and next", ((TextView) first.findViewById(R.id.btnSaveMed)).getText().toString());
            scenario.onActivity(a -> ((com.google.android.material.bottomsheet.BottomSheetDialogFragment)
                    meds.get().findFragmentByTag("AddMedSheet")).dismiss());
            SystemClock.sleep(800);

            // Second sheet (as after saving the first): the spray is chosen and shown, More still there.
            scenario.onActivity(a -> AddMedBottomSheet.showScanned(meds.get(), FOUND, 1, "file:///none.jpg"));
            SystemClock.sleep(1500);
            View second = sheet(scenario, meds.get());
            Chip spray = second.findViewById(R.id.chipFormSpray);
            assertEquals(View.VISIBLE, spray.getVisibility());
            assertTrue(spray.isChecked());
            assertEquals(View.VISIBLE, second.findViewById(R.id.chipFormMore).getVisibility());
            assertEquals(View.GONE, second.findViewById(R.id.chipFormInhaler).getVisibility());
            assertEquals("Sprays in bottle", ((TextView) second.findViewById(R.id.tvQuantityLabel)).getText().toString());
            assertTrue(((TextView) second.findViewById(R.id.tvScanHint)).getText().toString().startsWith("2 of 2"));
            assertEquals("Save medication", ((TextView) second.findViewById(R.id.btnSaveMed)).getText().toString());
            SystemClock.sleep(Long.getLong("scanFlowPauseMs", 0L));
        }
    }

    private static View sheet(ActivityScenario<MainActivity> scenario, FragmentManager fm) {
        AtomicReference<View> v = new AtomicReference<>();
        scenario.onActivity(a -> {
            Fragment f = fm.findFragmentByTag("AddMedSheet");
            assertNotNull("New medication sheet not shown", f);
            v.set(f.requireView());
        });
        return v.get();
    }
}
