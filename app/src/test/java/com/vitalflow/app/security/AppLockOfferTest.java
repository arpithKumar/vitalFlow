package com.vitalflow.app.security;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** When Home offers to turn on the app lock after a sign-in. */
public class AppLockOfferTest {

    @Test
    public void offeredOnceAfterSignInWhenThePhoneCanLock() {
        assertTrue(AppLockOffer.shouldOffer(true, false, true));
    }

    @Test
    public void notWithoutASignIn() {
        assertFalse(AppLockOffer.shouldOffer(false, false, true));
    }

    @Test
    public void notWhenTheLockIsAlreadyOn() {
        assertFalse(AppLockOffer.shouldOffer(true, true, true));
    }

    @Test
    public void notWhenThePhoneHasNoScreenLock() {
        assertFalse(AppLockOffer.shouldOffer(true, false, false));
    }
}
