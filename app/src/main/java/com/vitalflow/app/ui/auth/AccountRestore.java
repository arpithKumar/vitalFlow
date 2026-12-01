package com.vitalflow.app.ui.auth;

import android.widget.Toast;

import androidx.annotation.IdRes;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.vitalflow.app.R;
import com.vitalflow.app.data.repository.SyncRepository;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Last step of signing in: restore the account's data from the cloud, then open Home. Shared by the
 * login screen and the verify-email screen.
 */
final class AccountRestore {

    private AccountRestore() {
    }

    /** @param onFailure runs on the main thread if the restore could not run at all */
    static Disposable thenOpenHome(Fragment fragment, SyncRepository syncRepository,
                                   @IdRes int actionToHome, Runnable onFailure) {
        return Single.fromCallable(syncRepository::syncDataBlocking)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        success -> {
                            if (!fragment.isAdded()) return;
                            NavController nav = NavHostFragment.findNavController(fragment);
                            try {
                                nav.navigate(actionToHome);
                            } catch (IllegalArgumentException e) {
                                nav.navigate(R.id.homeFragment);
                            }
                            Toast.makeText(fragment.requireContext(),
                                    success ? "Account Synced Successfully ✅" : "Welcome Back! (Offline Mode)",
                                    Toast.LENGTH_SHORT).show();
                        },
                        error -> {
                            if (!fragment.isAdded()) return;
                            onFailure.run();
                            Toast.makeText(fragment.requireContext(), "Sync failed. Try again.",
                                    Toast.LENGTH_SHORT).show();
                        });
    }
}
