package com.vitalflow.app.ui.privacy;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseUser;
import com.vitalflow.app.R;
import com.vitalflow.app.auth.AuthProblem;
import com.vitalflow.app.data.account.AccountDeletion;
import com.vitalflow.app.data.account.LocalAccountData;
import com.vitalflow.app.data.repository.SyncRepository;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Confirms who the user is, then deletes the account. Lives in a ViewModel so turning the phone
 * mid-way neither stops the deletion nor starts it twice.
 */
@HiltViewModel
public class DeleteAccountViewModel extends ViewModel {

    private static final long AUTH_TIMEOUT_S = 30;

    public enum Status { IDLE, WORKING, DONE, FAILED }

    public static final class State {
        public final Status status;
        @StringRes
        public final int message;

        State(Status status, @StringRes int message) {
            this.status = status;
            this.message = message;
        }
    }

    private final SyncRepository syncRepository;
    private final LocalAccountData localAccountData;
    private final MutableLiveData<State> state = new MutableLiveData<>(new State(Status.IDLE, 0));
    private final CompositeDisposable disposables = new CompositeDisposable();

    @Inject
    public DeleteAccountViewModel(SyncRepository syncRepository, LocalAccountData localAccountData) {
        this.syncRepository = syncRepository;
        this.localAccountData = localAccountData;
    }

    public LiveData<State> getState() {
        return state;
    }

    public void delete(AuthCredential credential) {
        State current = state.getValue();
        if (current != null && current.status == Status.WORKING) return;
        state.setValue(new State(Status.WORKING, 0));

        disposables.add(Single.fromCallable(() -> run(credential))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(state::setValue,
                        error -> state.setValue(new State(Status.FAILED, R.string.auth_error_unknown))));
    }

    private State run(AuthCredential credential) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return new State(Status.FAILED, R.string.auth_error_unknown);

        // Firebase deletes an account only after a recent sign-in, and this also proves it is the owner.
        try {
            Tasks.await(user.reauthenticate(credential), AUTH_TIMEOUT_S, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new State(Status.FAILED, reauthMessage(e));
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
            return new State(Status.FAILED, reauthMessage(unwrap(e)));
        }

        AccountDeletion.Result result = AccountDeletion.run(new AccountDeletion.Steps() {
            @Override
            public void deleteCloudData() throws Exception {
                syncRepository.deleteAllCloudDataBlocking();
            }

            @Override
            public void deleteSignIn() throws Exception {
                Tasks.await(user.delete(), AUTH_TIMEOUT_S, TimeUnit.SECONDS);
            }

            @Override
            public void wipeThisPhone() {
                localAccountData.wipe();
            }
        });
        switch (result) {
            case DELETED:
                return new State(Status.DONE, R.string.delete_done);
            case SIGN_IN_FAILED:
                return new State(Status.FAILED, R.string.delete_failed_signin);
            default:
                return new State(Status.FAILED, R.string.delete_failed_cloud);
        }
    }

    @StringRes
    private static int reauthMessage(@Nullable Exception e) {
        if (e instanceof FirebaseAuthInvalidUserException
                && "ERROR_USER_MISMATCH".equals(((FirebaseAuthInvalidUserException) e).getErrorCode())) {
            return R.string.delete_wrong_google_account;
        }
        AuthProblem problem = AuthProblem.from(e);
        // This screen has no email field, so a refused credential can only be the password.
        return problem == AuthProblem.WRONG_EMAIL_OR_PASSWORD ? R.string.delete_wrong_password : problem.message;
    }

    @Nullable
    private static Exception unwrap(Exception e) {
        if (e instanceof ExecutionException && e.getCause() instanceof Exception) return (Exception) e.getCause();
        return e;
    }

    @Override
    protected void onCleared() {
        disposables.clear();
    }
}
