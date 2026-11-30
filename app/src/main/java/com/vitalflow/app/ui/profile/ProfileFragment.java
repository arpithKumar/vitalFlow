package com.vitalflow.app.ui.profile;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.bumptech.glide.Glide;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.vitalflow.app.R;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.repository.SyncRepository;
import com.vitalflow.app.databinding.FragmentProfileBinding;
import com.vitalflow.app.diagnostics.CrashReporting;
import com.vitalflow.app.security.AppLock;
import com.vitalflow.app.security.AppLockToggle;
import com.vitalflow.app.security.ScreenLock;
import com.vitalflow.app.ui.lock.AppLockDialogFragment;
import com.vitalflow.app.utils.DataExportHelper;
import com.vitalflow.app.utils.DataImportHelper;
import com.vitalflow.app.utils.NotificationHelper;
import com.vitalflow.app.utils.SecurePrefsHelper;
import com.vitalflow.app.workers.SyncWorker;

import java.text.MessageFormat;
import java.util.concurrent.TimeUnit;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

@AndroidEntryPoint
public class ProfileFragment extends Fragment {

    private FragmentProfileBinding binding;
    private SharedPreferences prefs;

    // For live "Last synced: X seconds ago" updates
    private final Handler timeHandler = new Handler(Looper.getMainLooper());
    private Runnable timeRunnable;

    // Initialized in onCreate() — after Hilt injects appDao, before onStart()
    private ActivityResultLauncher<String> importFileLauncher;

    @Inject
    SyncRepository syncRepository;

    @Inject
    AppDao appDao;

    @Inject
    CrashReporting crashReporting;

    @Inject
    AppLock appLock;

    private BiometricPrompt lockConfirmation;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Created on every onCreate so that a prompt left open across a rotation reports to this screen.
        lockConfirmation = createLockConfirmation();
        // appDao is injected by Hilt in onAttach(), so it is safe to capture here
        importFileLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(), uri -> {
                    if (uri == null || !isAdded()) return;
                    Toast.makeText(requireContext(), "Importing…", Toast.LENGTH_SHORT).show();
                    DataImportHelper.restoreFromExcel(requireContext(), uri, appDao,
                            new DataImportHelper.ImportCallback() {
                                @Override
                                public void onSuccess(int itemsRestored) {
                                    if (!isAdded()) return;
                                    requireActivity().runOnUiThread(() ->
                                            Toast.makeText(requireContext(),
                                                    "✅ Restored " + itemsRestored + " records",
                                                    Toast.LENGTH_LONG).show());
                                }

                                @Override
                                public void onError(String error) {
                                    if (!isAdded()) return;
                                    requireActivity().runOnUiThread(() ->
                                            Toast.makeText(requireContext(),
                                                    "❌ " + error, Toast.LENGTH_LONG).show());
                                }
                            });
                });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // 1. Initialize Preferences
        prefs = requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);

        // 2. Setup Animations (Cascade Effect for a premium feel)
        animateEntry(binding.cardProfile, 0);
//        animateEntry(binding.cardPro, 50);
        animateEntry(binding.lblCloud, 50);
        animateEntry(binding.cardSync, 100);
        animateEntry(binding.cardViewReport, 130);
        animateEntry(binding.cardImport, 145);

        animateEntry(binding.lblAi, 150);
        animateEntry(binding.cardGeminiConfig, 200);

        animateEntry(binding.lblPref, 250);
        animateEntry(binding.cardPrefs, 300);
        animateEntry(binding.btnLogout, 350);


        // 3. Back Button
        binding.btnBack.setOnClickListener(v -> {
            NavController navController = Navigation.findNavController(v);
            if (!navController.popBackStack()) {
                navController.navigate(R.id.homeFragment);
            }
        });

        // 4. Load User Data (Image & Name)
        updateUserUI();

        // 5. Edit Profile Logic
        binding.btnEditProfile.setOnClickListener(v -> showEditNameDialog());

        // 6. Pro Membership Logic (Gold Card)
        updateProCardUI();
        binding.cardPro.setOnClickListener(v -> handleProClick());
        binding.btnProAction.setOnClickListener(v -> handleProClick());

        // 7. Sync Logic (Dropdown & Button)
        setupSyncDropdown();
        setupPersonaSelector();
        binding.cardSync.setOnClickListener(v -> startSync());
        binding.cardViewReport.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_profile_to_report));
        binding.cardImport.setOnClickListener(v ->
                importFileLauncher.launch("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));

        // -----------------------------------------------------------
        // 8. GEMINI AI CONFIGURATION
        // -----------------------------------------------------------
        binding.cardGeminiConfig.setOnClickListener(v -> {
            com.vitalflow.app.ui.chatbot.GeminiKeyBottomSheet sheet = new com.vitalflow.app.ui.chatbot.GeminiKeyBottomSheet();
            sheet.setListener(this::updateGeminiStatusUI);
            sheet.show(getChildFragmentManager(), "GeminiKey");
        });
        updateGeminiStatusUI();

        // 10. Preferences (Dark Mode/Notifs) & Logout
        setupPreferences();
        binding.btnLogout.setOnClickListener(v -> {
            prefs.edit().putBoolean("biometric_enabled", false).apply();
            FirebaseAuth.getInstance().signOut();
            NavController navController = Navigation.findNavController(view);
            navController.navigate(R.id.action_profile_to_login);
        });
    }

    // ------------------------------------------------------------------------
    // SECTION: PRO MEMBERSHIP
    // ------------------------------------------------------------------------

    private void updateProCardUI() {
        boolean isPro = prefs.getBoolean("is_pro_member", false);

        if (isPro) {
            // PRO STATE (Gold)
            binding.bgPro.setBackgroundResource(R.drawable.bg_pro_gradient);
            binding.tvProTitle.setText("Gold Member");
            binding.tvProSubtitle.setText("Premium features active");
            binding.btnProAction.setText("ACTIVE");
            binding.btnProAction.setEnabled(false); // Can't "upgrade" again
        } else {
            // FREE STATE (White)
            binding.bgPro.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.app_surface));
            binding.tvProTitle.setText("Upgrade to Pro");
            binding.tvProSubtitle.setText("Unlock advanced insights");
            binding.btnProAction.setText("UPGRADE");
            binding.btnProAction.setEnabled(true);
        }

        binding.cardExport.setVisibility(View.VISIBLE);

        ImageView arrowIcon = binding.imgExportArrow;

        if (isPro) {
            binding.cardExport.setAlpha(1.0f);
            if (arrowIcon != null) arrowIcon.setImageResource(R.drawable.ic_chevron_right);
            binding.cardExport.setOnClickListener(v -> DataExportHelper.exportData(requireContext(), appDao));
        } else {
            binding.cardExport.setAlpha(0.6f);
            if (arrowIcon != null) arrowIcon.setImageResource(R.drawable.ic_lock);
            binding.cardExport.setOnClickListener(v -> showUpgradeDialog());
        }
    }

    private void handleProClick() {
        if (prefs.getBoolean("is_pro_member", false)) {
            Toast.makeText(getContext(), "You are already a Premium Member!", Toast.LENGTH_SHORT).show();
        } else {
            showUpgradeDialog();
        }
    }

    private void showUpgradeDialog() {
        String[] features = {
                "📊  Export Data to Excel (Doctor Ready)",
                "☁️  Secure Cloud Backup & Sync",
                "🤖  Advanced AI Health Insights",
                "📈  Unlimited History Trends",
                "🚫  Ad-Free Experience"
        };

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Unlock VitalFlow Premium 👑")
                .setItems(features, null) // Display features as a clean list
                .setPositiveButton("Subscribe - $4.99/mo", (dialog, which) -> {
                    // MOCK PURCHASE SUCCESS
                    prefs.edit().putBoolean("is_pro_member", true).apply();

                    // Refresh UI to unlock features immediately
                    updateProCardUI();

                    // Celebration Animation
                    binding.lottieSync.playAnimation();
                    Toast.makeText(getContext(), "Welcome to Pro Club!", Toast.LENGTH_LONG).show();
                    new Handler(Looper.getMainLooper()).postDelayed(() -> binding.lottieSync.cancelAnimation(), 2000);
                })
                .setNegativeButton("Maybe Later", (dialog, which) -> dialog.dismiss())
                .show();
    }

    // ------------------------------------------------------------------------
    // SECTION: USER PROFILE (Edit Name)
    // ------------------------------------------------------------------------

    private void updateUserUI() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            binding.tvName.setText(user.getDisplayName() != null ? user.getDisplayName() : "Healthy User");
            binding.tvEmail.setText(user.getEmail());
            if (user.getPhotoUrl() != null) {
                Glide.with(this).load(user.getPhotoUrl()).placeholder(R.drawable.ic_user_dummy).into(binding.imgProfile);
            }
        }
    }

    private void showEditNameDialog() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        EditText etName = new EditText(requireContext());
        etName.setText(user.getDisplayName());
        etName.setHint("Enter your name");
        etName.setPadding(50, 40, 50, 40);
        etName.setBackgroundResource(android.R.color.transparent);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Update Profile")
                .setMessage("Change your display name visible in the app.")
                .setView(etName)
                .setPositiveButton("Save", (dialog, which) -> {
                    String newName = etName.getText().toString().trim();
                    if (!newName.isEmpty()) {
                        UserProfileChangeRequest updates = new UserProfileChangeRequest.Builder()
                                .setDisplayName(newName)
                                .build();
                        user.updateProfile(updates).addOnCompleteListener(task -> {
                            if (task.isSuccessful()) {
                                binding.tvName.setText(newName);
                                Toast.makeText(getContext(), "Profile updated!", Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ------------------------------------------------------------------------
    // SECTION: CLOUD SYNC & SCHEDULING
    // ------------------------------------------------------------------------

    private void setupSyncDropdown() {
        String[] frequencies = new String[]{"Manual (Off)", "Daily", "Weekly", "Monthly"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, frequencies);
        AutoCompleteTextView dropdown = binding.dropdownSyncFreq;

        // IMPORTANT: setAdapter FIRST, then setText(text, false).
        // Reversed order caused the filter to run on the current text after recreation,
        // leaving only the matching item ("Manual") visible in the dropdown.
        dropdown.setAdapter(adapter);
        String savedFreq = prefs.getString("sync_frequency", "Manual (Off)");
        dropdown.setText(savedFreq, false); // false = do not filter adapter
        dropdown.dismissDropDown();
        dropdown.clearFocus();

        dropdown.setOnItemClickListener((parent, view, position, id) -> {
            String selected = frequencies[position];
            prefs.edit().putString("sync_frequency", selected).apply();
            scheduleAutoSync(selected);
            Toast.makeText(getContext(), "Auto-sync set to: " + selected, Toast.LENGTH_SHORT).show();

            dropdown.clearFocus();
        });
    }

    private void scheduleAutoSync(String frequency) {
        WorkManager workManager = WorkManager.getInstance(requireContext());
        String workName = "vitalflow_auto_sync";

        if (frequency.equals("Manual (Off)")) {
            workManager.cancelUniqueWork(workName);
            return;
        }

        long interval = 1;
        TimeUnit unit = TimeUnit.DAYS;

        unit = switch (frequency) {
            case "Daily" -> {
                interval = 1;
                yield TimeUnit.DAYS;
            }
            case "Weekly" -> {
                interval = 7;
                yield TimeUnit.DAYS;
            }
            case "Monthly" -> {
                interval = 30;
                yield TimeUnit.DAYS;
            }
            default -> unit;
        };

        PeriodicWorkRequest syncRequest = new PeriodicWorkRequest.Builder(SyncWorker.class, interval, unit).build();
        workManager.enqueueUniquePeriodicWork(workName, ExistingPeriodicWorkPolicy.UPDATE, syncRequest);
    }

    private void startSync() {
        binding.lottieSync.playAnimation();
        binding.tvSyncStatus.setText("Preparing...");
        binding.cardSync.setClickable(false);

        // Execute Sync
        syncRepository.syncDataToCloud(new SyncRepository.OnSyncListener() {
            @Override
            public void onProgress(int current, int total) {
                // Update text live: "Syncing: 5 / 20"
                if (binding == null) return;
                binding.tvSyncStatus.setText(MessageFormat.format("Syncing: {0} / {1}", current, total));
            }

            @Override
            public void onComplete(boolean success, String message) {
                if (binding == null) return;
                // UI: Stop Animation
                binding.lottieSync.cancelAnimation();
                binding.lottieSync.setProgress(0f);
                binding.cardSync.setClickable(true); // Unlock button

                if (success) {
                    // Save timestamp
                    prefs.edit().putLong("last_sync_timestamp", System.currentTimeMillis()).apply();
                    updateSyncStatusUI(); // Update text immediately
                    Toast.makeText(getContext(), "Backup Complete!", Toast.LENGTH_SHORT).show();
                } else {
                    binding.tvSyncStatus.setText("Failed: " + message);
                    Toast.makeText(getContext(), "Error: " + message, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    // ------------------------------------------------------------------------
    // SECTION: LIVE TIME UPDATER
    // ------------------------------------------------------------------------

    private void startLiveTimeUpdater() {
        timeRunnable = new Runnable() {
            @Override
            public void run() {
                if (binding == null || !isAdded()) return; // view already destroyed
                // Only update if we are NOT syncing (so we don't overwrite "Syncing: 5/20")
                if (binding.cardSync.isClickable()) {
                    updateSyncStatusUI();
                }
                // Run again in 1 second
                timeHandler.postDelayed(this, 1000);
            }
        };
        timeHandler.post(timeRunnable);
    }

    private void updateSyncStatusUI() {
        long lastSync = prefs.getLong("last_sync_timestamp", 0);
        if (lastSync == 0) {
            binding.tvSyncStatus.setText("Last synced: Never");
        } else {
            // Returns "5 seconds ago", "2 minutes ago", etc.
            CharSequence timeAgo = DateUtils.getRelativeTimeSpanString(
                    lastSync,
                    System.currentTimeMillis(),
                    DateUtils.SECOND_IN_MILLIS // High resolution
            );
            binding.tvSyncStatus.setText("Last synced: " + timeAgo);
        }
    }

    // ------------------------------------------------------------------------
    // SECTION: Connect to Gemini
    // ------------------------------------------------------------------------

    private void updateGeminiStatusUI() {
        String key = SecurePrefsHelper.getGeminiKey(requireContext());
        if (key != null && !key.isEmpty()) {
            binding.tvGeminiStatus.setText("Connected");
            binding.tvGeminiStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary));// Success Green
            binding.cardAiPersona.setVisibility(View.VISIBLE);
        } else {
            binding.tvGeminiStatus.setText("Tap to Connect");
            binding.tvGeminiStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary)); // Gray
            binding.cardAiPersona.setVisibility(View.GONE);
        }
    }

    // ------------------------------------------------------------------------
    // SECTION: PREFERENCES & UTILS
    // ------------------------------------------------------------------------

    private void applyOledMode(boolean enabled) {
        android.view.Window window = requireActivity().getWindow();
        if (enabled) {
            window.getDecorView().setBackgroundColor(android.graphics.Color.BLACK);
            requireView().setBackgroundColor(android.graphics.Color.BLACK);
        } else {
            window.getDecorView().setBackgroundResource(R.drawable.bg_page_gradient);
            requireView().setBackgroundResource(R.drawable.bg_page_gradient);
        }
    }

    private void setupPreferences() {
//        // Dark Mode
        SharedPreferences themePrefs = requireContext().getSharedPreferences("theme_prefs", Context.MODE_PRIVATE);
        binding.switchDarkMode.setChecked(themePrefs.getBoolean("is_dark_mode", false));
        binding.switchDarkMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            themePrefs.edit().putBoolean("is_dark_mode", isChecked).apply();
            AppCompatDelegate.setDefaultNightMode(isChecked ?
                    AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
            Toast.makeText(getContext(), isChecked ? "Dark Mode Active 🌙" : "Light Mode Active ☀️", Toast.LENGTH_SHORT).show();
        });

        // OLED True Black
        binding.switchOled.setChecked(themePrefs.getBoolean("oled_mode", false));
        binding.switchOled.setOnCheckedChangeListener((buttonView, isChecked) -> {
            themePrefs.edit().putBoolean("oled_mode", isChecked).apply();
            applyOledMode(isChecked);
            Toast.makeText(getContext(), isChecked ? "OLED Black Active ⬛" : "OLED Mode Off", Toast.LENGTH_SHORT).show();
        });

        // 2. Notifications
        binding.switchNotifications.setChecked(prefs.getBoolean("notifications", true));
        binding.switchNotifications.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean("notifications", isChecked).apply();
            if (isChecked) NotificationHelper.scheduleDailyReminder(requireContext(), 24 * 60);
            else NotificationHelper.cancelReminders(requireContext());
        });

        // 3. App lock. Switching it on or off needs a fingerprint or the screen lock.
        showLockSwitch(isLockEnabled());

        // 4. Anonymous crash reports (opt-in, off by default)
        binding.switchCrashReports.setChecked(crashReporting.isEnabled());
        binding.switchCrashReports.setOnCheckedChangeListener(
                (buttonView, isChecked) -> crashReporting.setEnabled(isChecked));
    }

    /** Shows the saved state on the switch without treating that as the user flipping it. */
    private void showLockSwitch(boolean enabled) {
        binding.switchBiometric.setOnCheckedChangeListener(null);
        binding.switchBiometric.setChecked(enabled);
        binding.switchBiometric.setOnCheckedChangeListener(
                (buttonView, turnOn) -> onLockSwitchFlipped(turnOn));
    }

    private void onLockSwitchFlipped(boolean turnOn) {
        // The switch goes back to the saved state until the change is confirmed.
        showLockSwitch(!turnOn);
        switch (AppLockToggle.stepFor(turnOn, ScreenLock.isSet(requireContext()))) {
            case CONFIRM_IDENTITY -> {
                appLock.onPromptShown();
                refreshLockState();
                lockConfirmation.authenticate(ScreenLock.promptInfo(
                        getString(R.string.app_lock_confirm_title),
                        getString(turnOn ? R.string.app_lock_confirm_on : R.string.app_lock_confirm_off)));
            }
            case APPLY_NOW -> saveLockSetting(turnOn);
            case NEEDS_SCREEN_LOCK -> Toast.makeText(requireContext(),
                    R.string.app_lock_needs_screen_lock, Toast.LENGTH_LONG).show();
        }
    }

    private BiometricPrompt createLockConfirmation() {
        return new BiometricPrompt(this, new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                appLock.onUnlocked();
                if (getContext() == null) return;
                // The lock cover may have appeared if the confirmation took long.
                refreshLockState();
                // A flip always means "the other value", which also holds after a rotation.
                saveLockSetting(!isLockEnabled());
            }

            @Override
            public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                appLock.onPromptDismissed();
                if (getContext() == null) return;
                refreshLockState();
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED
                        && errorCode != BiometricPrompt.ERROR_CANCELED) {
                    Toast.makeText(getContext(), errString, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    /** The activity covers or uncovers the screen and sets which way up it may be. */
    private void refreshLockState() {
        ((AppLockDialogFragment.Host) requireActivity()).onLockStateChanged();
    }

    private boolean isLockEnabled() {
        return requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE)
                .getBoolean("biometric_enabled", false);
    }

    private void saveLockSetting(boolean enabled) {
        requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("biometric_enabled", enabled).apply();
        if (binding != null) showLockSwitch(enabled);
        Toast.makeText(requireContext(),
                enabled ? R.string.app_lock_enabled : R.string.app_lock_disabled, Toast.LENGTH_SHORT).show();
    }

    private void animateEntry(View view, int delay) {
        view.setAlpha(0f);
        view.setTranslationY(50f);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delay)
                .setDuration(400)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    @Override
    public void onResume() {
        super.onResume();
        startLiveTimeUpdater();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (timeHandler != null && timeRunnable != null) {
            timeHandler.removeCallbacks(timeRunnable);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // Stop the clock when leaving the screen
        if (timeHandler != null && timeRunnable != null) {
            timeHandler.removeCallbacks(timeRunnable);
        }
    }

    private static class Persona {
        String name, description, example;

        Persona(String name, String description, String example) {
            this.name = name;
            this.description = description;
            this.example = example;
        }
    }

    private void setupPersonaSelector() {
        String savedPersona = prefs.getString("ai_persona", "Standard Coach");
        binding.tvCurrentPersona.setText(savedPersona);

        Persona[] personas = new Persona[]{
                new Persona("Standard Coach", "A friendly, balanced health assistant.", "\"Great job hitting your step goal today! Keep it up.\""),
                new Persona("Zen Master 🧘‍♀️", "Highly spiritual, calming and mindful.", "\"Breathe deeply. Your body needs rest today to find harmony.\""),
                new Persona("Cheerleader 📣", "Overly enthusiastic, high-energy hype.", "\"OMG you absolutely crushed your water goal! You're a Rockstar!\""),
                new Persona("Drill Sergeant 🪖", "Tough, loud, no-excuses military style.", "\"You are 500ml short on water. Drink up, soldier! No excuses.\"")
        };

        ArrayAdapter<Persona> adapter = new ArrayAdapter<>(requireContext(), 0, personas) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                if (convertView == null) {
                    convertView = LayoutInflater.from(getContext()).inflate(R.layout.item_persona, parent, false);
                }
                Persona p = getItem(position);
                if (p != null) {
                    ((TextView) convertView.findViewById(R.id.tvPersonaName)).setText(p.name);
                    ((TextView) convertView.findViewById(R.id.tvPersonaDesc)).setText(p.description);
                    ((TextView) convertView.findViewById(R.id.tvPersonaExample)).setText(p.example);
                }
                return convertView;
            }
        };

        binding.cardAiPersona.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Select Coach Personality")
                .setAdapter(adapter, (dialog, which) -> {
                    String selectedName = personas[which].name;
                    prefs.edit().putString("ai_persona", selectedName).apply();
                    binding.tvCurrentPersona.setText(selectedName);
                    Toast.makeText(getContext(), "Coach set to: " + selectedName, Toast.LENGTH_SHORT).show();
                })
                .show());
    }
}