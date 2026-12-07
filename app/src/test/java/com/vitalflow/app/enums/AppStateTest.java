package com.vitalflow.app.enums;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AppStateTest {

    @Test
    public void firstRun_goesToOnboarding_evenIfSignedIn() {
        assertEquals(AppState.FIRST_RUN, AppState.of(true, false));
        assertEquals(AppState.FIRST_RUN, AppState.of(true, true));
    }

    @Test
    public void afterOnboarding_signedInDecides() {
        assertEquals(AppState.LOGGED_IN, AppState.of(false, true));
        assertEquals(AppState.LOGGED_OUT, AppState.of(false, false));
    }
}
