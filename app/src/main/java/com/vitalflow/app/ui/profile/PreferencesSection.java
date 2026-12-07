package com.vitalflow.app.ui.profile;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.navigation.Navigation;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.R;
import com.vitalflow.app.databinding.FragmentProfileBinding;
import com.vitalflow.app.diagnostics.CrashReporting;
import com.vitalflow.app.privacy.AiConsent;
import com.vitalflow.app.reminders.MedReminderScheduler;
import com.vitalflow.app.ui.chatbot.GeminiKeyBottomSheet;
import com.vitalflow.app.ui.healthdata.HealthDataUseActivity;
import com.vitalflow.app.ui.meds.ExactAlarmSheet;
import com.vitalflow.app.ui.privacy.AiConsentSheet;
import com.vitalflow.app.ui.privacy.DeleteAccountSheet;
import com.vitalflow.app.ui.theme.ThemeMode;
import com.vitalflow.app.utils.NotificationHelper;
import com.vitalflow.app.utils.SecurePrefsHelper;

/**
 * Appearance, reminders, app lock, crash reports, AI (consent, Gemini key, coach persona),
 * privacy and account deletion.
 */
final class PreferencesSection extends ProfileSection {

    private static final String KEY_LOCK = "biometric_enabled";

    private record Persona(String name, String description, String example) {
    }

    private static final Persona[] PERSONAS = {
            new Persona("Standard Coach", "A friendly, balanced health assistant.", "\"Great job hitting your step goal today! Keep it up.\""),
            new Persona("Zen Master 🧘‍♀️", "Highly spiritual, calming and mindful.", "\"Breathe deeply. Your body needs rest today to find harmony.\""),
            new Persona("Cheerleader 📣", "Overly enthusiastic, high-energy hype.", "\"OMG you absolutely crushed your water goal! You're a Rockstar!\""),
            new Persona("Drill Sergeant 🪖", "Tough, loud, no-excuses military style.", "\"You are 500ml short on water. Drink up, soldier! No excuses.\"")
    };

    private final CrashReporting crashReporting;

    PreferencesSection(ProfileFragment host, FragmentProfileBinding binding, CrashReporting crashReporting) {
        super(host, binding);
        this.crashReporting = crashReporting;
        setupAppearance(binding);

        binding.switchNotifications.setChecked(prefs.getBoolean("notifications", true));
        binding.switchNotifications.setOnCheckedChangeListener((button, on) -> {
            prefs.edit().putBoolean("notifications", on).apply();
            if (on) NotificationHelper.scheduleDailyReminder(requireContext(), 24 * 60);
            else NotificationHelper.cancelReminders(requireContext());
        });

        // Switching the app lock on or off needs a fingerprint or the screen lock (the activity asks).
        showLockSwitch();

        binding.switchCrashReports.setChecked(crashReporting.isEnabled());
        binding.switchCrashReports.setOnCheckedChangeListener((button, on) -> crashReporting.setEnabled(on));

        // AI
        showAiSwitch(AiConsent.isAllowed(requireContext()));
        binding.cardGeminiConfig.setOnClickListener(v -> {
            GeminiKeyBottomSheet sheet = new GeminiKeyBottomSheet();
            sheet.setListener(this::showGeminiStatus);
            sheet.show(getChildFragmentManager(), "GeminiKey");
        });
        showGeminiStatus();
        setupPersona(binding);

        // Privacy and account
        binding.rowPrivacyPolicy.setOnClickListener(v -> openPrivacyPolicy());
        binding.rowHealthData.setOnClickListener(v ->
                host.startActivity(new Intent(requireContext(), HealthDataUseActivity.class)));
        binding.rowDeleteAccount.setOnClickListener(v -> DeleteAccountSheet.show(getChildFragmentManager(),
                getViewLifecycleOwner(), () -> {
                    if (this.binding == null) return;
                    Navigation.findNavController(this.binding.getRoot()).navigate(R.id.action_profile_to_login);
                }));
    }

    /** Coming back to the screen: the user may have changed "Alarms & reminders" in Android settings. */
    void resume() {
        showExactAlarmState();
    }

    // --- Appearance ---

    private void setupAppearance(FragmentProfileBinding binding) {
        showThemeMode(binding);
        binding.rowTheme.setOnClickListener(v -> chooseTheme());

        // True black is a dark-theme option: in light it would put dark text on black.
        boolean dark = ThemeMode.isDark(requireContext());
        binding.switchOled.setChecked(ThemeMode.isOledOn(requireContext()));
        binding.switchOled.setEnabled(dark);
        if (!dark) binding.switchOled.setContentDescription(getString(R.string.settings_oled_needs_dark));
        binding.switchOled.setOnCheckedChangeListener((button, on) -> {
            ThemeMode.setOled(requireContext(), on);
            // The OLED theme is applied when the screen is created; redraw it now.
            host.requireActivity().recreate();
        });
    }

    private void showThemeMode(FragmentProfileBinding binding) {
        binding.tvThemeMode.setText(label(ThemeMode.saved(requireContext())));
    }

    private void chooseTheme() {
        ThemeMode[] modes = ThemeMode.values();
        String[] labels = new String[modes.length];
        for (int i = 0; i < modes.length; i++) labels[i] = getString(label(modes[i]));
        int current = ThemeMode.saved(requireContext()).ordinal();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_theme)
                .setSingleChoiceItems(labels, current, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == current) return;
                    // Android redraws the open screens in the new theme.
                    ThemeMode.choose(requireContext(), modes[which]);
                })
                .show();
    }

    private static int label(ThemeMode mode) {
        return switch (mode) {
            case LIGHT -> R.string.settings_theme_light;
            case DARK -> R.string.settings_theme_dark;
            default -> R.string.settings_theme_system;
        };
    }

    // --- App lock ---

    /** Shows the saved state on the switch without treating that as the user flipping it. */
    void showLockSwitch() {
        if (binding == null) return;
        binding.switchBiometric.setOnCheckedChangeListener(null);
        binding.switchBiometric.setChecked(prefs.getBoolean(KEY_LOCK, false));
        binding.switchBiometric.setOnCheckedChangeListener((button, turnOn) -> {
            // The switch goes back to the saved state; it moves when the setting really changes.
            showLockSwitch();
            ((ProfileFragment.Host) host.requireActivity()).onAppLockSwitchRequested(turnOn);
        });
    }

    // --- AI ---

    /** Shows the saved choice without treating that as the user flipping the switch. */
    private void showAiSwitch(boolean allowed) {
        if (binding == null) return;
        binding.switchAiFeatures.setOnCheckedChangeListener(null);
        binding.switchAiFeatures.setChecked(allowed);
        binding.switchAiFeatures.setOnCheckedChangeListener((button, turnOn) -> {
            if (turnOn) {
                // Turning AI on shows what is sent first; the switch follows the answer.
                showAiSwitch(false);
                AiConsentSheet.ask(getChildFragmentManager(), getViewLifecycleOwner(), this::showAiSwitch);
            } else {
                AiConsent.set(requireContext(), AiConsent.State.DECLINED);
            }
        });
    }

    private void showGeminiStatus() {
        if (binding == null) return;
        String key = SecurePrefsHelper.getGeminiKey(requireContext());
        boolean connected = key != null && !key.isEmpty();
        binding.tvGeminiStatus.setText(connected ? "Connected" : "Tap to Connect");
        binding.tvGeminiStatus.setTextColor(ContextCompat.getColor(requireContext(),
                connected ? R.color.primary : R.color.text_secondary));
        binding.cardAiPersona.setVisibility(connected ? View.VISIBLE : View.GONE);
    }

    private void setupPersona(FragmentProfileBinding binding) {
        binding.tvCurrentPersona.setText(prefs.getString("ai_persona", "Standard Coach"));
        ArrayAdapter<Persona> adapter = new ArrayAdapter<>(requireContext(), 0, PERSONAS) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View row, @NonNull ViewGroup parent) {
                if (row == null) row = LayoutInflater.from(getContext()).inflate(R.layout.item_persona, parent, false);
                Persona p = getItem(position);
                if (p != null) {
                    ((TextView) row.findViewById(R.id.tvPersonaName)).setText(p.name());
                    ((TextView) row.findViewById(R.id.tvPersonaDesc)).setText(p.description());
                    ((TextView) row.findViewById(R.id.tvPersonaExample)).setText(p.example());
                }
                return row;
            }
        };
        binding.cardAiPersona.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Select Coach Personality")
                .setAdapter(adapter, (dialog, which) -> {
                    String name = PERSONAS[which].name();
                    prefs.edit().putString("ai_persona", name).apply();
                    if (this.binding != null) this.binding.tvCurrentPersona.setText(name);
                    Toast.makeText(getContext(), "Coach set to: " + name, Toast.LENGTH_SHORT).show();
                })
                .show());
    }

    // --- Reminders on time (Android 12+) ---

    /** "On-time reminders": exact medication alarms need the user's OK on Android 12+. */
    private void showExactAlarmState() {
        if (binding == null) return;
        boolean applies = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S;
        binding.rowExactAlarm.setVisibility(applies ? View.VISIBLE : View.GONE);
        binding.dividerExactAlarm.setVisibility(applies ? View.VISIBLE : View.GONE);
        if (!applies) return;
        boolean onTime = MedReminderScheduler.canRingOnTime(requireContext());
        binding.tvExactAlarmState.setText(onTime ? R.string.settings_exact_alarm_on : R.string.settings_exact_alarm_off);
        binding.tvExactAlarmState.setTextColor(ContextCompat.getColor(requireContext(),
                onTime ? R.color.med_status_taken : R.color.med_status_pending));
        binding.btnAllowExactAlarm.setVisibility(onTime ? View.GONE : View.VISIBLE);
        binding.btnAllowExactAlarm.setOnClickListener(v -> ExactAlarmSheet.openSystemSetting(requireContext()));
    }

    private void openPrivacyPolicy() {
        try {
            host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.privacy_policy_url))));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(requireContext(), R.string.privacy_policy_url, Toast.LENGTH_LONG).show();
        }
    }
}
