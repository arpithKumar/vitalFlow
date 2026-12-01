package com.vitalflow.app.ui.auth;

import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.vitalflow.app.R;
import com.vitalflow.app.auth.AuthProblem;
import com.vitalflow.app.auth.EmailVerification;
import com.vitalflow.app.data.repository.SyncRepository;
import com.vitalflow.app.databinding.FragmentVerifyEmailBinding;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.disposables.CompositeDisposable;

/**
 * "Check your inbox": an email-and-password account stays here until its email is confirmed. It
 * checks again each time the user comes back to the app, so returning from the email app is enough.
 * Back leaves the app; it never gets past this screen.
 */
@AndroidEntryPoint
public class VerifyEmailFragment extends Fragment {

    /** Firebase rejects verification emails sent in quick succession. */
    private static final long RESEND_WAIT_MS = 60_000L;

    @Inject
    SyncRepository syncRepository;

    private FragmentVerifyEmailBinding binding;
    private final CompositeDisposable disposables = new CompositeDisposable();
    private CountDownTimer resendTimer;
    private boolean checking;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentVerifyEmailBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            openLogin();
            return;
        }
        binding.tvVerifyEmail.setText(unbreakable(user.getEmail()));

        ViewCompat.setOnApplyWindowInsetsListener(binding.verifyScroll, (scroll, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            int side = Math.max(bars.left, bars.right);
            scroll.setPadding(side, bars.top, side, bars.bottom);
            return insets;
        });

        binding.btnVerified.setOnClickListener(v -> checkVerified(true));
        binding.btnResend.setOnClickListener(v -> resend());
        binding.btnOtherEmail.setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            openLogin();
        });
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(),
                new OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        requireActivity().moveTaskToBack(true);
                    }
                });
        if (savedInstanceState == null && getArguments() != null && getArguments().getBoolean("justSent")) {
            startResendWait();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        // Coming back from the email app: continue by itself if the link was opened.
        checkVerified(false);
    }

    /** @param userAsked show "not verified yet" only when the user tapped the button */
    private void checkVerified(boolean userAsked) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            openLogin();
            return;
        }
        if (checking) return;
        checking = true;
        setBusy(true);
        user.reload().addOnCompleteListener(task -> {
            checking = false;
            if (binding == null) return;
            FirebaseUser fresh = FirebaseAuth.getInstance().getCurrentUser();
            if (fresh != null && !EmailVerification.isRequired(fresh)) {
                binding.tvVerifyStatus.setVisibility(View.GONE);
                disposables.add(AccountRestore.thenOpenHome(this, syncRepository,
                        R.id.action_verify_to_home, () -> setBusy(false)));
                return;
            }
            setBusy(false);
            if (!task.isSuccessful()) {
                if (userAsked) showStatus(getString(AuthProblem.from(task.getException()).message));
            } else if (userAsked) {
                showStatus(getString(R.string.verify_not_yet));
            }
        });
    }

    private void resend() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            openLogin();
            return;
        }
        startResendWait();
        user.sendEmailVerification().addOnCompleteListener(task -> {
            if (binding == null) return;
            if (task.isSuccessful()) {
                binding.tvVerifyStatus.setVisibility(View.GONE);
                Toast.makeText(requireContext(), R.string.verify_resent, Toast.LENGTH_SHORT).show();
            } else {
                showStatus(getString(AuthProblem.from(task.getException()).message));
            }
        });
    }

    private void startResendWait() {
        binding.btnResend.setEnabled(false);
        if (resendTimer != null) resendTimer.cancel();
        resendTimer = new CountDownTimer(RESEND_WAIT_MS, 1_000L) {
            @Override
            public void onTick(long left) {
                if (binding != null) {
                    binding.btnResend.setText(getString(R.string.verify_resend_wait, (int) Math.ceil(left / 1000.0)));
                }
            }

            @Override
            public void onFinish() {
                if (binding == null) return;
                binding.btnResend.setEnabled(true);
                binding.btnResend.setText(R.string.verify_resend);
            }
        }.start();
    }

    /** Keeps an address in one piece: no line break after "@" or ".", unless it is wider than the screen. */
    private static String unbreakable(@Nullable String email) {
        if (email == null) return "";
        return email.replace("@", "@\u2060").replace(".", ".\u2060");
    }

    private void showStatus(String message) {
        binding.tvVerifyStatus.setText(message);
        binding.tvVerifyStatus.setVisibility(View.VISIBLE);
    }

    private void setBusy(boolean busy) {
        if (binding == null) return;
        binding.verifyProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        binding.btnVerified.setEnabled(!busy);
    }

    private void openLogin() {
        NavHostFragment.findNavController(this).navigate(R.id.action_verify_to_login);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (resendTimer != null) resendTimer.cancel();
        disposables.clear();
        binding = null;
    }
}
