package com.vitalflow.app.data.account;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Deleting an account removes the cloud data, then the sign-in, then this phone's copy, in that order. */
public class AccountDeletionTest {

    private final List<String> done = new ArrayList<>();
    private String failAt = "";

    private final AccountDeletion.Steps steps = new AccountDeletion.Steps() {
        @Override public void deleteCloudData() throws Exception { step("cloud"); }
        @Override public void deleteSignIn() throws Exception { step("sign-in"); }
        @Override public void wipeThisPhone() throws Exception { step("phone"); }
    };

    private void step(String name) throws Exception {
        if (name.equals(failAt)) throw new Exception(name + " failed");
        done.add(name);
    }

    @Test
    public void run_allSucceed_inOrder() {
        assertEquals(AccountDeletion.Result.DELETED, AccountDeletion.run(steps));
        assertEquals(List.of("cloud", "sign-in", "phone"), done);
    }

    @Test
    public void run_cloudFails_nothingElseIsTouched() {
        // The account must stay usable if its data could not be removed: the user can try again.
        failAt = "cloud";

        assertEquals(AccountDeletion.Result.CLOUD_FAILED, AccountDeletion.run(steps));
        assertEquals(List.of(), done);
    }

    @Test
    public void run_signInFails_phoneKept() {
        // The cloud data is gone but the account still exists; keep the phone's copy so nothing is lost
        // and the user can try again.
        failAt = "sign-in";

        assertEquals(AccountDeletion.Result.SIGN_IN_FAILED, AccountDeletion.run(steps));
        assertEquals(List.of("cloud"), done);
    }

    @Test
    public void run_phoneWipeFails_stillDeleted() {
        // The account and its cloud data are gone; leftovers on the phone are erased at the next sign-in.
        failAt = "phone";

        assertEquals(AccountDeletion.Result.DELETED, AccountDeletion.run(steps));
        assertEquals(List.of("cloud", "sign-in"), done);
    }
}
