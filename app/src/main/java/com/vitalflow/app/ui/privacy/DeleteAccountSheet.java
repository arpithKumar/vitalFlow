package com.vitalflow.app.ui.privacy;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import javax.inject.Inject;
import com.vitalflow.app.data.repository.DataTransfer;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.auth.UserInfo;
import com.vitalflow.app.utils.UiUtils;
import com.vitalflow.app.R;
import com.vitalflow.app.auth.GoogleIdTokens;
import com.vitalflow.app.auth.ReauthMethod;
import com.vitalflow.app.databinding.BottomSheetDeleteAccountBinding;

import java.util.ArrayList;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * "Delete your account?": lists what is deleted, asks for the password (or the Google account)
 * again, then deletes. The caller learns about a finished deletion through the fragment result API.
 */
@AndroidEntryPoint
public class DeleteAccountSheet extends BottomSheetDialogFragment {

    private static final String TAG = "DeleteAccount";
    private static final String REQUEST = "delete_account_result";

    /** "Export my data first": the same Excel export as Settings, here without Pro. */
    @Inject DataTransfer dataTransfer;

    private BottomSheetDeleteAccountBinding binding;
    private DeleteAccountViewModel viewModel;
    private ReauthMethod method = ReauthMethod.UNSUPPORTED;

    /** Shows the sheet; {@code onDeleted} runs once the account is gone. */
    public static void show(FragmentManager fragmentManager, LifecycleOwner owner, Runnable onDeleted) {
        if (fragmentManager.isStateSaved()) return;
        fragmentManager.setFragmentResultListener(REQUEST, owner, (key, result) -> onDeleted.run());
        if (fragmentManager.findFragmentByTag(TAG) == null) new DeleteAccountSheet().show(fragmentManager, TAG);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
        viewModel = new ViewModelProvider(this).get(DeleteAccountViewModel.class);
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
        binding = BottomSheetDeleteAccountBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // ✕ closes it, like Back, a swipe down or a tap outside.
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        binding.btnDeleteExport.setOnClickListener(v -> dataTransfer.export(requireContext()));
        // Which account this deletes.
        FirebaseUser account = FirebaseAuth.getInstance().getCurrentUser();
        String email = account != null ? account.getEmail() : null;
        binding.tvDeleteEmail.setVisibility(email != null && !email.isEmpty() ? View.VISIBLE : View.GONE);
        if (email != null) binding.tvDeleteEmail.setText(getString(R.string.delete_account_email, email));
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            List<String> providers = new ArrayList<>();
            for (UserInfo info : user.getProviderData()) providers.add(info.getProviderId());
            method = ReauthMethod.of(providers);
        }

        boolean password = method == ReauthMethod.PASSWORD;
        binding.layoutDeletePassword.setVisibility(password ? View.VISIBLE : View.GONE);
        binding.tvConfirmHow.setText(password ? R.string.delete_confirm_password : R.string.delete_confirm_google);
        if (method == ReauthMethod.UNSUPPORTED) {
            showError(R.string.delete_unsupported);
            binding.btnDeleteEverything.setEnabled(false);
        }

        binding.btnDeleteEverything.setOnClickListener(v -> confirmAndDelete(user));
        binding.btnDeleteCancel.setOnClickListener(v -> dismiss());
        viewModel.getState().observe(getViewLifecycleOwner(), this::render);
    }

    private void confirmAndDelete(@Nullable FirebaseUser user) {
        if (user == null) return;
        binding.tvDeleteStatus.setVisibility(View.GONE);
        if (method == ReauthMethod.PASSWORD) {
            CharSequence typed = binding.etDeletePassword.getText();
            String password = typed == null ? "" : typed.toString();
            String email = user.getEmail();
            if (password.isEmpty() || email == null) {
                binding.layoutDeletePassword.setError(getString(R.string.auth_password_required));
                return;
            }
            binding.layoutDeletePassword.setError(null);
            viewModel.delete(EmailAuthProvider.getCredential(email, password));
        } else if (method == ReauthMethod.GOOGLE) {
            GoogleIdTokens.request(requireActivity(), new GoogleIdTokens.Callback() {
                @Override
                public void onToken(String idToken) {
                    viewModel.delete(GoogleAuthProvider.getCredential(idToken, null));
                }

                @Override
                public void onNoAccount() {
                    showError(R.string.delete_no_google_account);
                }

                @Override
                public void onCancelled() {
                    // Nothing to do: the user chose not to confirm.
                }

                @Override
                public void onError(Exception e) {
                    showError(R.string.auth_error_unknown);
                }
            });
        }
    }

    private void render(DeleteAccountViewModel.State state) {
        boolean working = state.status == DeleteAccountViewModel.Status.WORKING;
        setCancelable(!working);
        binding.btnDeleteEverything.setEnabled(!working && method != ReauthMethod.UNSUPPORTED);
        binding.btnDeleteEverything.setText(working ? R.string.delete_in_progress : R.string.delete_confirm_button);
        binding.btnDeleteCancel.setEnabled(!working);
        binding.btnDeleteExport.setEnabled(!working);
        binding.etDeletePassword.setEnabled(!working);
        binding.deleteProgress.setVisibility(working ? View.VISIBLE : View.GONE);

        if (state.status == DeleteAccountViewModel.Status.FAILED) {
            showError(state.message);
        } else if (state.status == DeleteAccountViewModel.Status.DONE) {
            Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show();
            getParentFragmentManager().setFragmentResult(REQUEST, new Bundle());
            dismissAllowingStateLoss();
        }
    }

    private void showError(@StringRes int message) {
        binding.tvDeleteStatus.setText(message);
        binding.tvDeleteStatus.setVisibility(View.VISIBLE);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
