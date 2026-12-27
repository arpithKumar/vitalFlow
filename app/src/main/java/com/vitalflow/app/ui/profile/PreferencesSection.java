package com.vitalflow.app.ui.profile;

import android.content.Context;

import com.vitalflow.app.reminders.ReminderAlarms;
import com.vitalflow.app.reminders.ReportReminderCheck;
import com.vitalflow.app.reminders.ReportReminders;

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
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.ui.privacy.AiConsentSheet;
import com.vitalflow.app.ui.privacy.DeleteAccountSheet;
import com.vitalflow.app.ui.theme.ThemeMode;
import com.vitalflow.app.utils.SecurePrefsHelper;

/**
 * Appearance, reminders, app lock, crash reports, AI (consent, Gemini key, coach persona),
 * privacy and account deletion.
 */
final class PreferencesSection extends ProfileSection {

    private static final String KEY_LOCK = "biometric_enabled";

    private final CrashReporting crashReporting;

    PreferencesSection(ProfileFragment host, FragmentProfileBinding binding, CrashReporting crashReporting) {
        super(host, binding);
        this.crashReporting = crashReporting;
        setupAppearance(binding);
        SwitchRow.bind(binding.rowOled, binding.switchOled);
        SwitchRow.bind(binding.rowNotifications, binding.switchNotifications);
        SwitchRow.bind(binding.rowBiometric, binding.switchBiometric);
        SwitchRow.bind(binding.rowCrashReports, binding.switchCrashReports);
        SwitchRow.bind(binding.rowAiFeatures, binding.switchAiFeatures);

        binding.switchNotifications.setChecked(prefs.getBoolean("notifications", true));
        binding.switchNotifications.setOnCheckedChangeListener((button, on) -> {
            prefs.edit().putBoolean("notifications", on).apply();
            // Water reminders follow this switch (at the interval chosen on Home).
            ReminderAlarms.changed(requireContext(), ReminderAlarms.Kind.WATER);
        });

        // Reminders to look at the report: one popup, as the backup schedule.
        showReportReminders();
        binding.btnReportReminders.setOnClickListener(v -> chooseReportReminders());
        binding.rowReportReminders.setOnClickListener(v -> chooseReportReminders());

        // Switching the app lock on or off needs a fingerprint or the screen lock (the activity asks).
        showLockSwitch();

        binding.switchCrashReports.setChecked(crashReporting.isEnabled());
        binding.switchCrashReports.setOnCheckedChangeListener((button, on) -> crashReporting.setEnabled(on));

        // AI
        showAiSwitch(AiConsent.isAllowed(requireContext()));
        binding.cardVoiceHelp.setOnClickListener(v ->
                com.vitalflow.app.ui.home.VoiceHelpSheet.showExamples(getChildFragmentManager()));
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

    // --- Report reminders ---

    private static final int[] REPORT_CHOICES = {
            R.string.report_reminders_off, R.string.report_reminders_weekly,
            R.string.report_reminders_monthly, R.string.report_reminders_both};

    private ReportReminders.Choice reportChoice() {
        return ReportReminders.Choice.of(prefs.getBoolean(ReportReminderCheck.KEY_WEEKLY, true),
                prefs.getBoolean(ReportReminderCheck.KEY_MONTHLY, true));
    }

    private void showReportReminders() {
        if (binding == null) return;
        ReportReminders.Choice choice = reportChoice();
        // The button is short: "Both" there, the full wording in the popup.
        binding.btnReportReminders.setText(choice == ReportReminders.Choice.BOTH
                ? R.string.report_reminders_both_short : REPORT_CHOICES[choice.ordinal()]);
    }

    /** Off / Weekly / Monthly / Weekly and monthly, chosen like the backup schedule. */
    private void chooseReportReminders() {
        Context context = requireContext();
        String[] labels = new String[REPORT_CHOICES.length];
        for (int i = 0; i < labels.length; i++) labels[i] = context.getString(REPORT_CHOICES[i]);
        int current = reportChoice().ordinal();
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.settings_report_reminders)
                .setSingleChoiceItems(labels, current, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == current) return;
                    ReportReminders.Choice chosen = ReportReminders.Choice.values()[which];
                    prefs.edit().putBoolean(ReportReminderCheck.KEY_WEEKLY, chosen.weekly)
                            .putBoolean(ReportReminderCheck.KEY_MONTHLY, chosen.monthly).apply();
                    ReminderAlarms.changed(context, ReminderAlarms.Kind.REPORT);
                    if (chosen != ReportReminders.Choice.OFF) {
                        ExactAlarmSheet.askOnce(getChildFragmentManager(), context);
                    }
                    showReportReminders();
                })
                .show();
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
        binding.rowOled.setAlpha(dark ? 1f : 0.5f);
        if (!dark) binding.rowOled.setContentDescription(getString(R.string.settings_oled_needs_dark));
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
        binding.tvGeminiStatus.setText(connected ? R.string.settings_gemini_connected : R.string.settings_gemini_connect);
        binding.tvGeminiStatus.setTextColor(ContextCompat.getColor(requireContext(),
                connected ? R.color.lumen_hue_green : R.color.lumen_muted));
        binding.cardAiPersona.setVisibility(connected ? View.VISIBLE : View.GONE);
    }

    private void setupPersona(FragmentProfileBinding binding) {
        binding.tvCurrentPersona.setText(CoachPersona.of(prefs.getString("ai_persona", null)).label);
        CoachPersona[] personas = CoachPersona.values();
        ArrayAdapter<CoachPersona> adapter = new ArrayAdapter<>(requireContext(), 0, personas) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View row, @NonNull ViewGroup parent) {
                if (row == null) row = LayoutInflater.from(getContext()).inflate(R.layout.item_persona, parent, false);
                CoachPersona p = getItem(position);
                if (p != null) {
                    ((TextView) row.findViewById(R.id.tvPersonaName)).setText(p.label);
                    ((TextView) row.findViewById(R.id.tvPersonaDesc)).setText(p.description);
                    ((TextView) row.findViewById(R.id.tvPersonaExample)).setText(p.example);
                }
                return row;
            }
        };
        binding.cardAiPersona.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_persona_title)
                .setAdapter(adapter, (dialog, which) -> {
                    CoachPersona chosen = personas[which];
                    // The saved name stays the original one: the AI's tone reads it.
                    prefs.edit().putString("ai_persona", chosen.stored).apply();
                    if (this.binding != null) this.binding.tvCurrentPersona.setText(chosen.label);
                    Toast.makeText(getContext(), getString(R.string.settings_persona_set, getString(chosen.label)),
                            Toast.LENGTH_SHORT).show();
                })
                .show());
    }

    // --- Reminders on time (Android 12+) ---

    /** "On-time reminders": exact medication alarms need the user's OK on Android 12+. */
    private void showExactAlarmState() {
        if (binding == null) return;
        boolean applies = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S;
        binding.rowExactAlarm.setVisibility(applies ? View.VISIBLE : View.GONE);
        if (!applies) return;
        boolean onTime = MedReminderScheduler.canRingOnTime(requireContext());
        binding.tvExactAlarmState.setText(onTime ? R.string.settings_exact_alarm_on : R.string.settings_exact_alarm_off);
        binding.tvExactAlarmState.setTextColor(ContextCompat.getColor(requireContext(),
                onTime ? R.color.lumen_hue_green : R.color.lumen_hue_amber));
        binding.btnAllowExactAlarm.setVisibility(onTime ? View.GONE : View.VISIBLE);
        binding.btnAllowExactAlarm.setOnClickListener(v -> ExactAlarmSheet.openSystemSetting(requireContext()));
        // Battery savers: the person changes it in the app's own settings page.
        View.OnClickListener battery = v -> openAppSettings();
        binding.btnBatterySettings.setOnClickListener(battery);
        binding.rowBatteryNote.setOnClickListener(battery);
    }

    private void openAppSettings() {
        Intent intent = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + requireContext().getPackageName()));
        try {
            host.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            AppLog.warn("Settings", "No app settings screen", e);
        }
    }

    private void openPrivacyPolicy() {
        try {
            host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.privacy_policy_url))));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(requireContext(), R.string.privacy_policy_url, Toast.LENGTH_LONG).show();
        }
    }
}
