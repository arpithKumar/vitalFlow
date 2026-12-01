package com.vitalflow.app.auth;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public class ReauthMethodTest {

    @Test
    public void of_passwordAccount_asksForPassword() {
        assertEquals(ReauthMethod.PASSWORD, ReauthMethod.of(Arrays.asList("firebase", "password")));
    }

    @Test
    public void of_googleAccount_asksGoogle() {
        assertEquals(ReauthMethod.GOOGLE, ReauthMethod.of(Arrays.asList("firebase", "google.com")));
    }

    @Test
    public void of_bothLinked_prefersPassword() {
        assertEquals(ReauthMethod.PASSWORD, ReauthMethod.of(Arrays.asList("google.com", "password")));
    }

    @Test
    public void of_unknownProvider_cannotConfirm() {
        assertEquals(ReauthMethod.UNSUPPORTED, ReauthMethod.of(Collections.singletonList("firebase")));
    }
}
