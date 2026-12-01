package com.vitalflow.app.data.account;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Whose data is on this phone, and when it must be erased before an account syncs. */
public class LocalDataOwnerTest {

    @Test
    public void signIn_sameAccountAsTheData_keep() {
        assertEquals(LocalDataOwner.Action.KEEP, LocalDataOwner.onSignIn("uid-a", "uid-a"));
    }

    @Test
    public void signIn_differentAccount_wipe() {
        // Otherwise the sync would upload the other account's data into this one.
        assertEquals(LocalDataOwner.Action.WIPE, LocalDataOwner.onSignIn("uid-a", "uid-b"));
    }

    @Test
    public void signIn_ownerUnknown_wipe() {
        // After a log out (already empty), a new install (empty), or data left by an older version
        // whose owner was never recorded: erasing is safe, and in the last case necessary.
        assertEquals(LocalDataOwner.Action.WIPE, LocalDataOwner.onSignIn(null, "uid-b"));
    }

    @Test
    public void appStart_signedIn_ownerUnknown_adopt() {
        // Someone already signed in when this version arrives: the data on the phone is theirs.
        assertEquals(LocalDataOwner.Action.ADOPT, LocalDataOwner.onAppStart(null, "uid-a"));
    }

    @Test
    public void appStart_ownerKnown_keep() {
        assertEquals(LocalDataOwner.Action.KEEP, LocalDataOwner.onAppStart("uid-a", "uid-a"));
    }

    @Test
    public void appStart_signedOut_keep() {
        assertEquals(LocalDataOwner.Action.KEEP, LocalDataOwner.onAppStart("uid-a", null));
    }
}
