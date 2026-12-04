package com.vitalflow.app.ui.profile;

import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.navigation.Navigation;

import com.bumptech.glide.Glide;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.vitalflow.app.R;
import com.vitalflow.app.data.account.LocalAccountData;
import com.vitalflow.app.data.repository.DataTransfer;
import com.vitalflow.app.data.repository.SyncRepository;
import com.vitalflow.app.databinding.FragmentProfileBinding;

import java.util.concurrent.TimeUnit;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** Name and photo, the (mock) Pro membership with Excel export, and logging out. */
final class AccountSection extends ProfileSection {

    private static final long LOGOUT_BACKUP_TIMEOUT_S = 30;
    private static final String KEY_PRO = "is_pro_member";

    private final SyncRepository sync;
    private final LocalAccountData localData;
    private final DataTransfer dataTransfer;

    AccountSection(ProfileFragment host, FragmentProfileBinding binding,
                   SyncRepository sync, LocalAccountData localData, DataTransfer dataTransfer) {
        super(host, binding);
        this.sync = sync;
        this.localData = localData;
        this.dataTransfer = dataTransfer;
        showUser();
        binding.btnEditProfile.setOnClickListener(v -> editName());
        showPro();
        binding.cardPro.setOnClickListener(v -> onProTapped());
        binding.btnProAction.setOnClickListener(v -> onProTapped());
        binding.btnLogout.setOnClickListener(v -> confirmLogOut());
    }

    // --- Name and photo ---

    private void showUser() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || binding == null) return;
        binding.tvName.setText(user.getDisplayName() != null ? user.getDisplayName() : "Healthy User");
        binding.tvEmail.setText(user.getEmail());
        if (user.getPhotoUrl() != null) {
            Glide.with(host).load(user.getPhotoUrl()).placeholder(R.drawable.ic_user_dummy).into(binding.imgProfile);
        }
    }

    private void editName() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        EditText field = new EditText(requireContext());
        field.setText(user.getDisplayName());
        field.setHint("Enter your name");
        field.setPadding(50, 40, 50, 40);
        field.setBackgroundResource(android.R.color.transparent);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Update Profile")
                .setMessage("Change your display name visible in the app.")
                .setView(field)
                .setPositiveButton("Save", (dialog, which) -> {
                    String name = field.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(getContext(), R.string.profile_name_empty, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    user.updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(name).build())
                            .addOnCompleteListener(task -> {
                                if (binding == null) return; // left the screen meanwhile
                                if (task.isSuccessful()) {
                                    binding.tvName.setText(name);
                                    Toast.makeText(getContext(), "Profile updated!", Toast.LENGTH_SHORT).show();
                                } else {
                                    Toast.makeText(getContext(), R.string.profile_name_not_saved, Toast.LENGTH_LONG).show();
                                }
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // --- Pro membership (no real billing yet) ---

    private boolean isPro() {
        return prefs.getBoolean(KEY_PRO, false);
    }

    private void showPro() {
        if (binding == null) return;
        boolean pro = isPro();
        if (pro) {
            binding.bgPro.setBackgroundResource(R.drawable.bg_pro_gradient);
            binding.tvProTitle.setText("Gold Member");
            binding.tvProSubtitle.setText("Premium features active");
            binding.btnProAction.setText("ACTIVE");
        } else {
            binding.bgPro.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.app_surface));
            binding.tvProTitle.setText("Upgrade to Pro");
            binding.tvProSubtitle.setText("Unlock advanced insights");
            binding.btnProAction.setText("UPGRADE");
        }
        binding.btnProAction.setEnabled(!pro);

        // Excel export is a Pro feature.
        binding.cardExport.setVisibility(View.VISIBLE);
        binding.cardExport.setAlpha(pro ? 1f : 0.6f);
        binding.imgExportArrow.setImageResource(pro ? R.drawable.ic_chevron_right : R.drawable.ic_lock);
        binding.cardExport.setOnClickListener(v -> {
            if (isPro()) dataTransfer.export(requireContext());
            else showUpgrade();
        });
    }

    private void onProTapped() {
        if (isPro()) Toast.makeText(getContext(), "You are already a Premium Member!", Toast.LENGTH_SHORT).show();
        else showUpgrade();
    }

    private void showUpgrade() {
        String[] features = {
                "📊  Export Data to Excel (Doctor Ready)",
                "☁️  Secure Cloud Backup & Sync",
                "🤖  Advanced AI Health Insights",
                "📈  Unlimited History Trends",
                "🚫  Ad-Free Experience"
        };
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Unlock VitalFlow Premium 👑")
                .setItems(features, null)
                .setPositiveButton("Subscribe - $4.99/mo", (dialog, which) -> {
                    // Mock purchase: no payment is taken.
                    prefs.edit().putBoolean(KEY_PRO, true).apply();
                    if (binding == null) return;
                    showPro();
                    binding.lottieSync.playAnimation();
                    Toast.makeText(getContext(), "Welcome to Pro Club!", Toast.LENGTH_LONG).show();
                    binding.lottieSync.postDelayed(() -> {
                        if (binding != null) binding.lottieSync.cancelAnimation();
                    }, 2000);
                })
                .setNegativeButton("Maybe Later", (dialog, which) -> dialog.dismiss())
                .show();
    }

    // --- Log out: back up, then erase this phone's copy of the account ---

    private void confirmLogOut() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.logout_title)
                .setMessage(R.string.logout_message)
                .setPositiveButton(R.string.logout_confirm, (d, w) -> backUpThenLogOut())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void backUpThenLogOut() {
        showLoggingOut(true);
        disposables.add(Single.fromCallable(sync::syncDataBlocking)
                // Offline, a cloud write can wait indefinitely.
                .timeout(LOGOUT_BACKUP_TIMEOUT_S, TimeUnit.SECONDS)
                .onErrorReturnItem(false)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(backedUp -> {
                    if (binding == null) return;
                    if (backedUp) logOut();
                    else askLogOutAnyway();
                }));
    }

    private void askLogOutAnyway() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.logout_backup_failed_title)
                .setMessage(R.string.logout_backup_failed_message)
                .setPositiveButton(R.string.logout_anyway, (d, w) -> logOut())
                .setNegativeButton(R.string.logout_stay, (d, w) -> showLoggingOut(false))
                .setOnCancelListener(d -> showLoggingOut(false))
                .show();
    }

    private void logOut() {
        disposables.add(Completable.fromAction(localData::wipe)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    FirebaseAuth.getInstance().signOut();
                    if (binding == null) return;
                    Navigation.findNavController(binding.getRoot()).navigate(R.id.action_profile_to_login);
                }, error -> {
                    if (binding == null) return;
                    showLoggingOut(false);
                    Toast.makeText(requireContext(), R.string.logout_failed, Toast.LENGTH_LONG).show();
                }));
    }

    private void showLoggingOut(boolean busy) {
        if (binding == null) return;
        binding.btnLogout.setEnabled(!busy);
        binding.btnLogout.setText(busy ? R.string.logout_in_progress : R.string.logout_button);
    }
}
