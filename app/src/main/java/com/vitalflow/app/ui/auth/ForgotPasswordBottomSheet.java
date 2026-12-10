package com.vitalflow.app.ui.auth;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuth;
import com.vitalflow.app.utils.UiUtils;
import com.vitalflow.app.R;
import com.vitalflow.app.auth.AuthProblem;
import com.vitalflow.app.auth.CredentialRules;
import com.vitalflow.app.databinding.BottomSheetForgotPasswordBinding;

/**
 * Sends a password-reset email. The result never says whether the email has an account, so the form
 * cannot be used to find out who uses VitalFlow.
 */
public class ForgotPasswordBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_EMAIL = "email";

    private BottomSheetForgotPasswordBinding binding;

    public static ForgotPasswordBottomSheet withEmail(String email) {
        ForgotPasswordBottomSheet sheet = new ForgotPasswordBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_EMAIL, email);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = BottomSheetForgotPasswordBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // ✕ closes it, like Back, a swipe down or a tap outside.
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        if (savedInstanceState == null && getArguments() != null) {
            binding.etResetEmail.setText(getArguments().getString(ARG_EMAIL, ""));
        }
        binding.btnSendReset.setOnClickListener(v -> send());
    }

    private void send() {
        CharSequence text = binding.etResetEmail.getText();
        String email = text == null ? "" : text.toString().trim();
        if (!CredentialRules.isValidEmail(email)) {
            binding.layoutResetEmail.setError(getString(email.isEmpty()
                    ? R.string.auth_email_required : R.string.auth_email_invalid));
            return;
        }
        binding.layoutResetEmail.setError(null);
        binding.btnSendReset.setEnabled(false);
        FirebaseAuth.getInstance().sendPasswordResetEmail(email).addOnCompleteListener(task -> {
            if (binding == null) return;
            Exception e = task.getException();
            // Only problems the user can fix are reported; "no such account" looks like success.
            if (e instanceof FirebaseNetworkException || e instanceof FirebaseTooManyRequestsException) {
                binding.btnSendReset.setEnabled(true);
                binding.layoutResetEmail.setError(getString(AuthProblem.from(e).message));
                return;
            }
            binding.tvResetBody.setText(R.string.reset_sent);
            binding.layoutResetEmail.setVisibility(View.GONE);
            binding.btnSendReset.setVisibility(View.GONE);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
