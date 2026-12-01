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
    public void read_isStepsHeartRateSleepAndActiveCalories() {
        assertEquals(Set.of(
                "android.permission.health.READ_STEPS",
                "android.permission.health.READ_HEART_RATE",
                "android.permission.health.READ_SLEEP",
                "android.permission.health.READ_ACTIVE_CALORIES_BURNED"), HealthDataPermissions.READ);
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
