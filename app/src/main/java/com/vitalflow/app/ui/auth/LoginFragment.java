package com.vitalflow.app.ui.auth;

import static androidx.core.content.ContextCompat.getDrawable;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.GoogleAuthProvider;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.R;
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

        if (isLogin) {
            binding.tvHeader.setText("Welcome Back");
            binding.tvSubHeader.setText("Please enter your details to sign in.");
            binding.btnAuthAction.setText("Log In");
        } else {
            binding.tvHeader.setText("Create Account");
            binding.tvSubHeader.setText("Join us to start your healthy journey.");
            binding.btnAuthAction.setText("Sign Up");
        }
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
        int color = ContextCompat.getColor(requireContext(), met ? R.color.trend_up : R.color.text_secondary);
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
                    navigateToHome();
                } else {
                    showProblem(AuthProblem.from(task.getException()));
                }
            });
        }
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
                Toast.makeText(requireContext(), "Sign In Failed", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showAddAccountSnackbar() {
        // 1. Create the Snackbar
        Snackbar snackbar = Snackbar.make(binding.getRoot(), "No Google Account found", 5000);

        // 2. Customize the Background (Dark Pill Shape)
        View view = snackbar.getView();         // Remove default background
        view.setBackgroundTintList(null);    // Remove default dark tint
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(28f * getResources().getDisplayMetrics().density); // Pill shape
        bg.setColor(ContextCompat.getColor(requireContext(), R.color.primary)); // Dark Grey background
        view.setBackground(bg);

        // 3. Customize Margins (Floating effect)
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        float d = getResources().getDisplayMetrics().density;

        TextView tv = view.findViewById(com.google.android.material.R.id.snackbar_text);
        Drawable googleIcon = getDrawable(requireContext(), R.drawable.ic_google);

        if (googleIcon != null) {
            // Size the icon to be small and neat (24dp)
            googleIcon.setBounds(0, 0, (int) (24 * d), (int) (24 * d));

            // Tint the icon to match the text (Dark Teal)
            DrawableCompat.setTintList(googleIcon, null);

            // Set the icon to the LEFT of the text
            // (left, top, right, bottom)
            tv.setCompoundDrawables(googleIcon, null, null, null);

            // Add space between Icon and Text (12dp)
            tv.setCompoundDrawablePadding((int) (12 * d));
        }

        TextView btnAction = view.findViewById(com.google.android.material.R.id.snackbar_action);
        Drawable arrowIcon = getDrawable(requireContext(), R.drawable.ic_arrow_right);

        if (arrowIcon != null) {
            // Size the arrow slightly smaller (e.g., 18dp) for a clean look
            int arrowSize = (int) (18 * d);
            arrowIcon.setBounds(0, 0, arrowSize, arrowSize);

            // TINT the arrow to match the text color
            androidx.core.graphics.drawable.DrawableCompat.setTint(arrowIcon, Color.WHITE);

            // Set to RIGHT of text (left, top, right, bottom)
            btnAction.setCompoundDrawables(null, null, arrowIcon, null);

            // Padding between "ADD ACCOUNT" and ">"
            btnAction.setCompoundDrawablePadding((int) (4 * d));
        }

        // Margins: Left=16dp, Top=0, Right=16dp, Bottom=24dp
        // (Reduced bottom margin since Login screen has no bottom nav)
        params.setMargins((int) (16 * d), 0, (int) (16 * d), (int) (24 * d));
        view.setLayoutParams(params);

        // 4. Customize Text Colors
        snackbar.setTextColor(Color.WHITE);
        snackbar.setActionTextColor(ContextCompat.getColor(requireContext(), R.color.text_on_primary_soft));

        // 5. Set the Action
        snackbar.setAction("ADD ACCOUNT", v -> {
            openAddAccountSettings();
        });

        snackbar.show();
    }

    private void openAddAccountSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_ADD_ACCOUNT);
            intent.putExtra(Settings.EXTRA_ACCOUNT_TYPES, new String[]{"com.google"});
            startActivity(intent);
        } catch (ActivityNotFoundException ex) {
            Toast.makeText(requireContext(), "Please go to Settings -> Accounts", Toast.LENGTH_LONG).show();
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

    private void navigateToHome() {
        setLoading(true);
        binding.btnAuthAction.setText("Restoring Data...");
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