package com.vitalflow.app.ui.auth;

import android.widget.Toast;

import androidx.annotation.IdRes;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.vitalflow.app.R;
import com.vitalflow.app.security.AppLockOffer;
import com.vitalflow.app.data.account.LocalAccountData;
import com.vitalflow.app.data.repository.SyncRepository;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Last step of signing in: make sure the phone holds only this account's data, restore the account's
 * data from the cloud, then open Home.
 */
final class AccountRestore {

    private AccountRestore() {
    }

    /** @param onFailure runs on the main thread if the restore could not run at all */
    static Disposable thenOpenHome(Fragment fragment, SyncRepository syncRepository, LocalAccountData localData,
                                   @IdRes int actionToHome, Runnable onFailure) {
        return Single.fromCallable(() -> {
                    FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                    if (user == null) return false;
                    // Another account's data must never be uploaded into this one.
                    localData.prepareForSignIn(user.getUid());
                    return syncRepository.syncDataBlocking();
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        success -> {
                            if (!fragment.isAdded()) return;
                            // Home offers to turn on the app lock once after a sign-in.
                            AppLockOffer.markPending(fragment.requireContext());
                            NavController nav = NavHostFragment.findNavController(fragment);
                            try {
                                nav.navigate(actionToHome);
                            } catch (IllegalArgumentException e) {
                                nav.navigate(R.id.homeFragment);
                            }
                            Toast.makeText(fragment.requireContext(),
                                    success ? R.string.auth_synced : R.string.auth_offline_welcome,
                                    Toast.LENGTH_SHORT).show();
                        },
                        error -> {
                            if (!fragment.isAdded()) return;
                            onFailure.run();
                            Toast.makeText(fragment.requireContext(), R.string.auth_sync_failed,
                                    Toast.LENGTH_SHORT).show();
                        });
    }
}
