package com.vitalflow.app.ui.profile;

import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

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
import com.vitalflow.app.ui.lumen.TouchTargets;

import java.util.concurrent.TimeUnit;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Name and photo, the (mock) Pro membership with Excel export, and logging out.
 */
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
        TouchTargets.atLeast48dp(binding.btnEditProfile); // a small badge, a 48 dp touch
        showPro();
        binding.cardPro.setOnClickListener(v -> onProTapped());
        binding.btnProAction.setOnClickListener(v -> onProTapped());
        binding.tvProBadge.setOnClickListener(v -> onProTapped());
        binding.btnLogout.setOnClickListener(v -> confirmLogOut());
    }

    // --- Name and photo ---

    private void showUser() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || binding == null) return;
        // The account's name, else the one typed during onboarding, else a friendly default.
        String name = user.getDisplayName() != null && !user.getDisplayName().trim().isEmpty()
                ? user.getDisplayName().trim() : prefs.getString("onboard_name", "").trim();
        if (name.isEmpty()) name = getString(R.string.settings_name_unknown);
        binding.tvName.setText(name);
        binding.tvEmail.setText(user.getEmail());
        showInitial(name);
        if (user.getPhotoUrl() != null) {
            binding.imgProfile.setVisibility(View.VISIBLE);
            Glide.with(host).load(user.getPhotoUrl()).into(binding.imgProfile);
        }
    }

    /**
     * The first letter of the name, shown until (or instead of) a photo.
     */
    private void showInitial(String name) {
        if (binding == null) return;
        int first = name.codePointAt(0);
        binding.tvInitial.setText(new String(Character.toChars(Character.toUpperCase(first))));
    }

    private void editName() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        EditText field = new EditText(requireContext());
        field.setText(user.getDisplayName());
        field.setHint(R.string.settings_edit_hint);
        field.setPadding(50, 40, 50, 40);
        field.setBackgroundResource(android.R.color.transparent);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_edit_title)
                .setMessage(R.string.settings_edit_message)
                .setView(field)
                .setPositiveButton(R.string.settings_edit_save, (dialog, which) -> {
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
                                    showInitial(name);
                                    Toast.makeText(getContext(), R.string.settings_name_saved, Toast.LENGTH_SHORT).show();
                                } else {
                                    Toast.makeText(getContext(), R.string.profile_name_not_saved, Toast.LENGTH_LONG).show();
                                }
                            });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    // --- Pro membership (no real billing yet) ---

    private boolean isPro() {
        return prefs.getBoolean(KEY_PRO, false);
    }

    private void showPro() {
        if (binding == null) return;
        boolean pro = isPro();
        // Pro members get a badge beside their name; the bubble is only there to upgrade.
        binding.cardPro.setVisibility(pro ? View.GONE : View.VISIBLE);
        binding.tvProBadge.setVisibility(pro ? View.VISIBLE : View.GONE);
        binding.tvProBadge.setContentDescription(getString(R.string.settings_pro_badge_described));
        binding.tvProTitle.setText(pro ? R.string.settings_pro_active_title : R.string.settings_pro_title);
        binding.tvProSubtitle.setText(pro ? R.string.settings_pro_active_subtitle : R.string.settings_pro_subtitle);
        binding.btnProAction.setText(pro ? R.string.settings_pro_active : R.string.settings_pro_action);
        // Stays tappable when active: it then says you are already a member.
        binding.btnProAction.setEnabled(true);

        // Excel export is a Pro feature: a lock until then (the row stays readable; the lock says it).
        binding.imgExportArrow.setImageResource(pro ? R.drawable.ic_tb_chevron_right : R.drawable.ic_lock);
        binding.cardExport.setContentDescription(pro ? null : getString(R.string.settings_export_locked));
        binding.cardExport.setOnClickListener(v -> {
            if (isPro()) dataTransfer.export(requireContext());
            else showUpgrade();
        });
    }

    private void onProTapped() {
        if (isPro())
            Toast.makeText(getContext(), R.string.settings_pro_already, Toast.LENGTH_SHORT).show();
        else showUpgrade();
    }

    private void showUpgrade() {
        String[] features = {
                getString(R.string.settings_pro_feature_excel),
                getString(R.string.settings_pro_feature_backup),
                getString(R.string.settings_pro_feature_ai),
                getString(R.string.settings_pro_feature_history),
                getString(R.string.settings_pro_feature_ads)
        };
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_pro_sheet_title)
                .setItems(features, null)
                .setPositiveButton(R.string.settings_pro_subscribe, (dialog, which) -> {
                    // Mock purchase: no payment is taken.
                    prefs.edit().putBoolean(KEY_PRO, true).apply();
                    if (binding == null) return;
                    showPro();
                    Toast.makeText(getContext(), R.string.settings_pro_welcome, Toast.LENGTH_LONG).show();
                })
                .setNegativeButton(R.string.settings_pro_later, (dialog, which) -> dialog.dismiss())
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
