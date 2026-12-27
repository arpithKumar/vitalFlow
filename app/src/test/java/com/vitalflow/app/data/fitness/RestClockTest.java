package com.vitalflow.app.data.fitness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RestClockTest {

    @Test
    public void startsCountsDown_addsThirtySeconds_andEnds() {
        RestClock clock = RestClock.start(90, 1_000);
        assertTrue(clock.running(1_000));
        assertEquals(90, clock.secondsLeft(1_000));
        assertEquals(60, clock.secondsLeft(31_000));
        RestClock more = clock.plus(30, 31_000);
        assertEquals(90, more.secondsLeft(31_000));
        assertFalse(more.running(121_000));
        assertEquals(0, more.secondsLeft(200_000));
    }

    @Test
    public void addingAfterItEnded_startsFromNow() {
        RestClock clock = RestClock.start(10, 0);
        assertEquals(30, clock.plus(30, 60_000).secondsLeft(60_000));
    }

    @Test
    public void secondsLeft_roundsUp_soItNeverShowsZeroWhileRunning() {
        RestClock clock = RestClock.start(90, 0);
        assertEquals(1, clock.secondsLeft(89_500));
    }
}
