package com.vitalflow.app.a11y;

import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckPreset;
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType;
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityHierarchyCheck;
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityHierarchyCheckResult;
import com.google.android.apps.common.testing.accessibility.framework.Parameters;
import com.google.android.apps.common.testing.accessibility.framework.uielement.AccessibilityHierarchyAndroid;
import com.google.android.apps.common.testing.accessibility.framework.utils.contrast.BitmapImage;
import com.vitalflow.app.MainActivity;
import com.vitalflow.app.R;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Runs Google's Accessibility Test Framework (the checks behind Accessibility Scanner) on each main
 * screen of the real app: labels, touch target size, text contrast (against a screenshot), and
 * more. Needs the app signed in on the device, with the phone's animations off. Errors (touch
 * targets, labels…) fail the test. Contrast findings are logged under A11Y_AUDIT for review only:
 * the checker estimates colours from a screenshot, and the floating bar covering the bottom of a
 * page makes it misread what is underneath.
 */
@RunWith(AndroidJUnit4.class)
public class AccessibilityAuditTest {

    private static final String TAG = "A11Y_AUDIT";

    @Test
    public void mainScreens_haveNoAccessibilityErrors() {
        List<String> errors = new ArrayList<>();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            settle();
            errors.addAll(audit(scenario, "Home"));
            for (int[] tab : new int[][]{{R.id.medsFragment}, {R.id.vitalsFragment}, {R.id.periodFragment}}) {
                press(scenario, tab[0]);
                settle();
                errors.addAll(audit(scenario, InstrumentationRegistry.getInstrumentation().getTargetContext()
                        .getResources().getResourceEntryName(tab[0])));
            }
            press(scenario, R.id.homeFragment);
            settle();
            press(scenario, R.id.avatarFrame);
            settle();
            errors.addAll(audit(scenario, "Settings"));
        }
        assertTrue("Accessibility errors (see logcat " + TAG + "):\n" + String.join("\n", errors), errors.isEmpty());
    }

    /** Presses a view as a tap would (the floating bar's items are partly covered by its edge). */
    private static void press(ActivityScenario<MainActivity> scenario, int id) {
        scenario.onActivity(a -> a.findViewById(id).performClick());
    }

    private static void settle() {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        SystemClock.sleep(1500);
    }

    /** Runs every current check on the screen; returns the errors and logs everything found. */
    private static List<String> audit(ActivityScenario<MainActivity> scenario, String screen) {
        AtomicReference<View> root = new AtomicReference<>();
        scenario.onActivity(a -> root.set(a.getWindow().getDecorView()));
        Bitmap shot = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        List<String> errors = new ArrayList<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            AccessibilityHierarchyAndroid hierarchy = AccessibilityHierarchyAndroid.newBuilder(root.get()).build();
            Parameters parameters = new Parameters();
            if (shot != null) parameters.putScreenCapture(new BitmapImage(shot));
            for (AccessibilityHierarchyCheck check :
                    AccessibilityCheckPreset.getAccessibilityHierarchyChecksForPreset(AccessibilityCheckPreset.LATEST)) {
                for (AccessibilityHierarchyCheckResult r : check.runCheckOnHierarchy(hierarchy, null, parameters)) {
                    AccessibilityCheckResultType type = r.getType();
                    if (type != AccessibilityCheckResultType.ERROR && type != AccessibilityCheckResultType.WARNING) continue;
                    String element = r.getElement() != null ? describe(r.getElement()) : "";
                    String line = String.format(Locale.ROOT, "[%s] %s %s: %s | %s", screen, type,
                            check.getClass().getSimpleName(), r.getMessage(Locale.ENGLISH), element);
                    Log.w(TAG, line);
                    if (type == AccessibilityCheckResultType.ERROR) errors.add(line);
                }
            }
        });
        return errors;
    }

    private static String describe(com.google.android.apps.common.testing.accessibility.framework.uielement.ViewHierarchyElement e) {
        return "id=" + e.getResourceName() + " class=" + e.getClassName() + " text=" + e.getText()
                + " desc=" + e.getContentDescription() + " bounds=" + e.getBoundsInScreen();
    }
}
