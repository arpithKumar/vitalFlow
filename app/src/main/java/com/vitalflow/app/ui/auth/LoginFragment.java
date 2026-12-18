package com.vitalflow.app.ui.auth;


import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.schedulers.Schedulers;
import io.reactivex.rxjava3.core.Single;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.transition.TransitionManager;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import android.content.Context;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.GoogleAuthProvider;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.R;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.auth.AuthProblem;
import com.vitalflow.app.auth.CredentialRules;
import com.vitalflow.app.auth.GoogleIdTokens;
import com.vitalflow.app.data.account.LocalAccountData;
import com.vitalflow.app.data.repository.SyncRepository;
import com.vitalflow.app.databinding.FragmentLoginBinding;


import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.disposables.CompositeDisposable;

@AndroidEntryPoint
public class LoginFragment extends Fragment {

    private FragmentLoginBinding binding;
    private FirebaseAuth mAuth;
    private boolean isLoginMode = true; // True = Login, False = SignUp
    private final CompositeDisposable disposables = new CompositeDisposable();

    @Inject
    SyncRepository syncRepository;

    @Inject
    LocalAccountData localAccountData;

    @Nullable
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.fade(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentLoginBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        mAuth = FirebaseAuth.getInstance();

        // Content starts below the status bar (the waves run behind it).
        int basePadding = binding.cardLogin.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            binding.cardLogin.setPadding(binding.cardLogin.getPaddingLeft(), basePadding + top,
                    binding.cardLogin.getPaddingRight(), binding.cardLogin.getPaddingBottom());
            return insets;
        });

        // Click Listeners
        binding.btnAuthAction.setOnClickListener(v -> handleEmailAuth());
        binding.btnGoogle.setOnClickListener(v -> launchGoogleSignIn());
        binding.tvForgotPassword.setOnClickListener(v ->
                ForgotPasswordBottomSheet.withEmail(textOf(binding.etEmail.getText(), true))
                        .show(getChildFragmentManager(), "ForgotPassword"));

        // Errors go away as soon as the user edits the field; sign-up shows the password rules live.
        binding.etEmail.addTextChangedListener(afterChange(() -> clearError(binding.layoutEmail)));
        binding.etPassword.addTextChangedListener(afterChange(() -> {
            clearError(binding.layoutPassword);
            updatePasswordRules();
        }));

        // Toggle Switcher Logic
        binding.toggleAuthMode.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) {
                if (checkedId == R.id.btnTabLogin) {
                    updateUiMode(true);
                } else if (checkedId == R.id.btnTabSignup) {
                    updateUiMode(false);
                }
            }
        });
    }

    private void updateUiMode(boolean isLogin) {
        this.isLoginMode = isLogin;

        // Animate UI Changes
        TransitionManager.beginDelayedTransition(binding.cardLogin);

        binding.tvHeader.setText(isLogin ? R.string.auth_login_title : R.string.auth_signup_title);
        binding.tvSubHeader.setText(isLogin ? R.string.auth_login_subtitle : R.string.auth_signup_subtitle);
        binding.btnAuthAction.setText(isLogin ? R.string.auth_login_action : R.string.auth_signup_action);
        binding.tvForgotPassword.setVisibility(isLogin ? View.VISIBLE : View.GONE);
        binding.layoutPasswordRules.setVisibility(isLogin ? View.GONE : View.VISIBLE);
        clearError(binding.layoutEmail);
        clearError(binding.layoutPassword);
        updatePasswordRules();
    }

    /** Ticks each sign-up rule as the password meets it. */
    private void updatePasswordRules() {
        String password = textOf(binding.etPassword.getText(), false);
        showRule(binding.tvRuleLength, CredentialRules.isLongEnough(password));
        showRule(binding.tvRuleCommon, !password.isEmpty() && !CredentialRules.isCommon(password));
    }

    private void showRule(TextView rule, boolean met) {
        int color = ContextCompat.getColor(requireContext(), met ? R.color.lumen_hue_green : R.color.lumen_muted);
        rule.setCompoundDrawablesRelativeWithIntrinsicBounds(
                met ? R.drawable.ic_rule_met : R.drawable.ic_rule_unmet, 0, 0, 0);
        androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(rule,
                android.content.res.ColorStateList.valueOf(color));
        rule.setTextColor(color);
    }

    /** Removes the error and the space it took, so the form does not keep a gap. */
    private static void clearError(com.google.android.material.textfield.TextInputLayout layout) {
        layout.setError(null);
        layout.setErrorEnabled(false);
    }

    /** Field text, never null. Emails are trimmed; passwords are taken exactly as typed. */
    private static String textOf(@Nullable CharSequence text, boolean trim) {
        if (text == null) return "";
        return trim ? text.toString().trim() : text.toString();
    }

    private static android.text.TextWatcher afterChange(Runnable action) {
        return new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(android.text.Editable s) { action.run(); }
        };
    }

    // --- EMAIL / PASSWORD AUTH ---
    private void handleEmailAuth() {
        String email = textOf(binding.etEmail.getText(), true);
        String password = textOf(binding.etPassword.getText(), false);
        if (!inputLooksRight(email, password)) return;

        setLoading(true);
        if (isLoginMode) {
            mAuth.signInWithEmailAndPassword(email, password).addOnCompleteListener(task -> {
                if (binding == null) return;
                setLoading(false);
                if (task.isSuccessful()) navigateToHome();
                else showProblem(AuthProblem.from(task.getException()));
            });
        } else {
            mAuth.createUserWithEmailAndPassword(email, password).addOnCompleteListener(task -> {
                if (binding == null) return;
                setLoading(false);
                if (task.isSuccessful()) {
                    saveOnboardingName();
                    navigateToHome();
                } else {
                    showProblem(AuthProblem.from(task.getException()));
                }
            });
        }
    }

    /** A new email account takes the name typed during onboarding, so it shows on every phone. */
    private void saveOnboardingName() {
        FirebaseUser user = mAuth.getCurrentUser();
        String name = requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE)
                .getString("onboard_name", "").trim();
        if (user == null || name.isEmpty()) return;
        user.updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(name).build())
                .addOnFailureListener(e -> AppLog.warn("Auth", "Name not saved to the new account", e));
    }

    /** Checks the fields before asking Firebase, and marks the field that needs fixing. */
    private boolean inputLooksRight(String email, String password) {
        boolean ok = true;
        if (email.isEmpty()) {
            binding.layoutEmail.setError(getString(R.string.auth_email_required));
            ok = false;
        } else if (!CredentialRules.isValidEmail(email)) {
            binding.layoutEmail.setError(getString(R.string.auth_email_invalid));
            ok = false;
        }
        if (password.isEmpty()) {
            binding.layoutPassword.setError(getString(R.string.auth_password_required));
            ok = false;
        } else if (!isLoginMode) {
            switch (CredentialRules.newPasswordProblem(password)) {
                case TOO_SHORT -> {
                    binding.layoutPassword.setError(getString(R.string.auth_password_too_short));
                    ok = false;
                }
                case TOO_COMMON -> {
                    binding.layoutPassword.setError(getString(R.string.auth_password_too_common));
                    ok = false;
                }
                case NONE -> { }
            }
        }
        return ok;
    }

    /** Shows the problem on the field it is about, or as a short message. */
    private void showProblem(AuthProblem problem) {
        switch (problem) {
            case WRONG_EMAIL_OR_PASSWORD, WEAK_PASSWORD ->
                    binding.layoutPassword.setError(getString(problem.message));
            case EMAIL_IN_USE -> binding.layoutEmail.setError(getString(problem.message));
            default -> Toast.makeText(requireContext(), problem.message, Toast.LENGTH_LONG).show();
        }
    }

    private void launchGoogleSignIn() {
        setLoading(true);
        GoogleIdTokens.request(requireActivity(), new GoogleIdTokens.Callback() {
            @Override
            public void onToken(String idToken) {
                if (binding != null) firebaseAuthWithGoogle(idToken);
            }

            @Override
            public void onNoAccount() {
                if (binding == null) return;
                setLoading(false);
                showAddAccountSnackbar();
            }

            @Override
            public void onCancelled() {
                if (binding != null) setLoading(false);
            }

            @Override
            public void onError(Exception e) {
                if (binding == null) return;
                setLoading(false);
                AppLog.error("Auth", "Google sign-in failed", e);
                Toast.makeText(requireContext(), R.string.auth_google_failed, Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** No Google account on the phone: offer to add one in Android settings. */
    private void showAddAccountSnackbar() {
        Snackbar snackbar = Snackbar.make(binding.getRoot(), R.string.auth_no_google_account, 6000);
        View view = snackbar.getView();
        view.setBackgroundTintList(null);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(28f * getResources().getDisplayMetrics().density);
        bg.setColor(ContextCompat.getColor(requireContext(), R.color.lumen_ink));
        view.setBackground(bg);
        snackbar.setTextColor(ContextCompat.getColor(requireContext(), R.color.lumen_card));
        snackbar.setActionTextColor(ContextCompat.getColor(requireContext(), R.color.lumen_signal));
        snackbar.setAction(R.string.auth_add_account, v -> openAddAccountSettings());
        snackbar.show();
    }

    private void openAddAccountSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_ADD_ACCOUNT);
            intent.putExtra(Settings.EXTRA_ACCOUNT_TYPES, new String[]{"com.google"});
            startActivity(intent);
        } catch (ActivityNotFoundException ex) {
            Toast.makeText(requireContext(), R.string.auth_open_accounts, Toast.LENGTH_LONG).show();
        }
    }

    private void firebaseAuthWithGoogle(String idToken) {
        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        mAuth.signInWithCredential(credential)
                .addOnCompleteListener(task -> {
                    setLoading(false);
                    if (binding == null) return;
                    if (task.isSuccessful()) {
                        navigateToHome();
                    } else {
                        Toast.makeText(requireContext(), AuthProblem.from(task.getException()).message,
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    /**
     * Signed in. If this phone still holds another account's data (it logged out but kept its data),
     * ask before removing it: it must not be synced into this account.
     */
    private void navigateToHome() {
        setLoading(true);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            restoreThenOpenHome();
            return;
        }
        disposables.add(Single.fromCallable(() -> localAccountData.holdsAnotherAccount(user.getUid()))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(other -> {
                    if (binding == null) return;
                    if (!other) {
                        restoreThenOpenHome();
                        return;
                    }
                    new MaterialAlertDialogBuilder(requireContext())
                            .setTitle(R.string.auth_other_account_title)
                            .setMessage(R.string.auth_other_account_message)
                            .setPositiveButton(R.string.auth_other_account_continue, (d, w) -> restoreThenOpenHome())
                            .setNegativeButton(android.R.string.cancel, (d, w) -> stayLoggedOut())
                            .setOnCancelListener(d -> stayLoggedOut())
                            .show();
                }, e -> restoreThenOpenHome()));
    }

    /** Chose not to remove the other account's data: sign this one out again, nothing changed. */
    private void stayLoggedOut() {
        FirebaseAuth.getInstance().signOut();
        if (binding == null) return;
        setLoading(false);
        updateUiMode(isLoginMode);
    }

    private void restoreThenOpenHome() {
        if (binding == null) return;
        binding.btnAuthAction.setText(R.string.auth_restoring);
        disposables.add(AccountRestore.thenOpenHome(this, syncRepository, localAccountData, R.id.action_login_to_home,
                () -> {
                    if (binding == null) return;
                    setLoading(false);
                    updateUiMode(isLoginMode);
                }));
    }

    private void setLoading(boolean isLoading) {
        binding.progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        binding.btnAuthAction.setEnabled(!isLoading);
        binding.btnGoogle.setEnabled(!isLoading);
        binding.etEmail.setEnabled(!isLoading);
        binding.etPassword.setEnabled(!isLoading);
        binding.toggleAuthMode.setEnabled(!isLoading);
        binding.tvForgotPassword.setEnabled(!isLoading);
    }
}
