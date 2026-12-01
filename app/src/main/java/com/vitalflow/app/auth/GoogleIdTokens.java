package com.vitalflow.app.auth;

import android.app.Activity;
import android.os.CancellationSignal;

import androidx.core.content.ContextCompat;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;

import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.vitalflow.app.R;

/**
 * Asks the user to pick a Google account and returns its ID token, for signing in and for confirming
 * identity before deleting the account. Results arrive on the main thread.
 */
public final class GoogleIdTokens {

    public interface Callback {
        void onToken(String idToken);

        /** No Google account is set up on this phone. */
        void onNoAccount();

        /** The user closed the account picker. */
        void onCancelled();

        void onError(Exception e);
    }

    private GoogleIdTokens() {
    }

    public static void request(Activity activity, Callback callback) {
        GetGoogleIdOption option = new GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false) // every account on the phone, not only ones used before
                .setServerClientId(activity.getString(R.string.default_web_client_id))
                .setAutoSelectEnabled(false) // always show the picker
                .build();
        GetCredentialRequest request = new GetCredentialRequest.Builder().addCredentialOption(option).build();

        CredentialManager.create(activity).getCredentialAsync(activity, request, new CancellationSignal(),
                ContextCompat.getMainExecutor(activity),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse response) {
                        if (response.getCredential() instanceof CustomCredential credential
                                && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) {
                            try {
                                callback.onToken(GoogleIdTokenCredential.createFrom(credential.getData()).getIdToken());
                            } catch (Exception e) {
                                callback.onError(e);
                            }
                        } else {
                            callback.onError(new IllegalStateException("Unexpected credential type"));
                        }
                    }

                    @Override
                    public void onError(GetCredentialException e) {
                        if (e instanceof NoCredentialException) callback.onNoAccount();
                        else if (e instanceof GetCredentialCancellationException) callback.onCancelled();
                        else callback.onError(e);
                    }
                });
    }
}
