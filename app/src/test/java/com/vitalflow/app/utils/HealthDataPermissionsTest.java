package com.vitalflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Set;

/** The Health Connect permissions VitalFlow asks for. It only reads. */
public class HealthDataPermissionsTest {

    private static final String BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND";

    @Test
    public void read_isDayStatsPlusBloodPressureOxygenAndWeight() {
        assertEquals(Set.of(
                "android.permission.health.READ_STEPS",
                "android.permission.health.READ_HEART_RATE",
                "android.permission.health.READ_SLEEP",
                "android.permission.health.READ_ACTIVE_CALORIES_BURNED",
                "android.permission.health.READ_BLOOD_PRESSURE",
                "android.permission.health.READ_OXYGEN_SATURATION",
                "android.permission.health.READ_WEIGHT"), HealthDataPermissions.READ);
    }

    @Test
    public void notYetAsked_firstTime_isEverythingMissing() {
        assertEquals(Set.of("a", "b"), HealthDataPermissions.notYetAsked(Set.of("a", "b"), Set.of(), Set.of()));
    }

    @Test
    public void notYetAsked_afterAnUpdateAddsPermissions_isOnlyTheNewOnes() {
        // Asked for a and b in an older version and the user refused b; c is new.
        assertEquals(Set.of("c"), HealthDataPermissions.notYetAsked(Set.of("a", "b", "c"), Set.of("a"), Set.of("a", "b")));
    }

    @Test
    public void notYetAsked_whenEverythingMissingWasAskedBefore_isEmpty() {
        assertTrue(HealthDataPermissions.notYetAsked(Set.of("a", "b"), Set.of("a"), Set.of("a", "b")).isEmpty());
    }

    @Test
    public void toRequest_whereBackgroundReadingIsSupported_includesIt() {
        assertTrue(HealthDataPermissions.toRequest(true).contains(BACKGROUND));
        assertTrue(HealthDataPermissions.toRequest(true).containsAll(HealthDataPermissions.READ));
    }

    @Test
    public void toRequest_whereBackgroundReadingIsNotSupported_leavesItOut() {
        assertFalse(HealthDataPermissions.toRequest(false).contains(BACKGROUND));
        assertEquals(HealthDataPermissions.READ, HealthDataPermissions.toRequest(false));
    }
}
