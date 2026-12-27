package com.vitalflow.app.data.fitness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HealthConnectWorkoutsTest {

    @Test
    public void aSession_becomesYourWorkout_fromHealthConnect() {
        Workout w = HealthConnectWorkouts.of("abc", 1_000, 1_801_000, "Running", null, 99);
        assertEquals("hc:abc", w.id);
        assertEquals("", w.personId);
        assertTrue(w.fromHealthConnect());
        assertEquals("Running", w.activity);
        assertEquals("Run", w.name);
        assertEquals(30, w.minutes());
        assertEquals(99, w.updatedAt);
        assertNull(w.routineId);
    }

    @Test
    public void theSessionsOwnTitle_winsOverTheActivity() {
        assertEquals("Sunday long run", HealthConnectWorkouts.of("x", 0, 60_000, "Running", "  Sunday long run ", 0).name);
        assertEquals("Workout", HealthConnectWorkouts.of("x", 0, 60_000, null, "", 0).name);
    }

    @Test
    public void anEndBeforeTheStart_isClampedToTheStart() {
        Workout w = HealthConnectWorkouts.of("x", 5_000, 1_000, "Yoga", null, 0);
        assertEquals(5_000, w.endedAt);
    }
}
