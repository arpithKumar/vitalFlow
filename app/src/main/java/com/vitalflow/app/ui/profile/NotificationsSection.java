package com.vitalflow.app.ui.profile;

import android.content.Context;
import android.text.format.DateFormat;
import android.view.View;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.vitalflow.app.R;
import com.vitalflow.app.databinding.FragmentProfileBinding;
import com.vitalflow.app.reminders.HealthReminders;
import com.vitalflow.app.ui.lumen.LumenPickers;
import com.vitalflow.app.ui.meds.ExactAlarmSheet;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Settings › Notifications: the health reminders (doses left today, period coming, fertile window,
 * reading check-in) with their times and reading types. Water, medicine and report reminders sit in
 * the same group and are set up by {@link PreferencesSection}.
 */
final class NotificationsSection extends ProfileSection {

    private static final String PICK_DOSES = "pick_doses_time";
    private static final String PICK_CYCLE = "pick_cycle_time";
    private static final String PICK_SLEEP = "pick_sleep_time";

    NotificationsSection(ProfileFragment host, FragmentProfileBinding binding) {
        super(host, binding);
        Context c = requireContext();
        LumenPickers.dropStale(getParentFragmentManager(), PICK_DOSES, PICK_CYCLE, PICK_SLEEP);

        SwitchRow.bind(binding.rowDosesLeft, binding.switchDosesLeft);
        binding.switchDosesLeft.setChecked(HealthReminders.isOn(c, HealthReminders.Slot.DOSES));
        binding.switchDosesLeft.setOnCheckedChangeListener((b, on) -> {
            HealthReminders.setOn(requireContext(), HealthReminders.Slot.DOSES, on);
            if (on) ExactAlarmSheet.askOnce(getChildFragmentManager(), requireContext());
            show();
        });
        binding.btnDosesLeftTime.setOnClickListener(v -> pickTime(HealthReminders.Slot.DOSES, PICK_DOSES));
        SwitchRow.bind(binding.rowSleepReminder, binding.switchSleepReminder);
        binding.switchSleepReminder.setChecked(HealthReminders.isOn(c, HealthReminders.Slot.SLEEP));
        binding.switchSleepReminder.setOnCheckedChangeListener((b, on) -> {
            HealthReminders.setOn(requireContext(), HealthReminders.Slot.SLEEP, on);
            if (on) ExactAlarmSheet.askOnce(getChildFragmentManager(), requireContext());
            show();
        });
        binding.btnSleepReminderTime.setOnClickListener(v -> pickTime(HealthReminders.Slot.SLEEP, PICK_SLEEP));

        SwitchRow.bind(binding.rowPeriodComing, binding.switchPeriodComing);
        binding.switchPeriodComing.setChecked(HealthReminders.isOn(c, HealthReminders.Slot.CYCLE));
        binding.switchPeriodComing.setOnCheckedChangeListener((b, on) -> {
            HealthReminders.setOn(requireContext(), HealthReminders.Slot.CYCLE, on);
            if (on) ExactAlarmSheet.askOnce(getChildFragmentManager(), requireContext());
            show();
        });
        binding.btnPeriodTime.setOnClickListener(v -> pickTime(HealthReminders.Slot.CYCLE, PICK_CYCLE));

        SwitchRow.bind(binding.rowFertile, binding.switchFertile);
        binding.switchFertile.setChecked(HealthReminders.fertileOn(c));
        binding.switchFertile.setOnCheckedChangeListener((b, on) -> HealthReminders.setFertileOn(requireContext(), on));

        SwitchRow.bind(binding.rowReadingCheck, binding.switchReadingCheck);
        binding.switchReadingCheck.setChecked(HealthReminders.isOn(c, HealthReminders.Slot.READINGS));
        binding.switchReadingCheck.setOnCheckedChangeListener((b, on) -> {
            HealthReminders.setOn(requireContext(), HealthReminders.Slot.READINGS, on);
            if (on) ExactAlarmSheet.askOnce(getChildFragmentManager(), requireContext());
            show();
        });
        Set<String> types = HealthReminders.readingTypes(c);
        for (Chip chip : readingChips()) {
            chip.setChecked(types.contains(String.valueOf(chip.getTag())));
            chip.setOnCheckedChangeListener((b, on) -> saveReadingTypes());
        }
        show();
    }

    private Chip[] readingChips() {
        return new Chip[]{binding.chipRemindBP, binding.chipRemindHR, binding.chipRemindSpo2, binding.chipRemindWeight};
    }

    private void saveReadingTypes() {
        if (binding == null) return;
        Set<String> chosen = new HashSet<>();
        for (Chip chip : readingChips()) if (chip.isChecked()) chosen.add(String.valueOf(chip.getTag()));
        HealthReminders.setReadingTypes(requireContext(), chosen);
    }

    /** Times and reading types show only while their reminder is on; the fertile window follows the cycle one. */
    private void show() {
        if (binding == null) return;
        Context c = requireContext();
        showTime(binding.btnDosesLeftTime, R.string.settings_doses_left, binding.switchDosesLeft.isChecked(),
                HealthReminders.time(c, HealthReminders.Slot.DOSES));
        showTime(binding.btnPeriodTime, R.string.settings_period_coming, binding.switchPeriodComing.isChecked(),
                HealthReminders.time(c, HealthReminders.Slot.CYCLE));
        showTime(binding.btnSleepReminderTime, R.string.settings_sleep_reminder, binding.switchSleepReminder.isChecked(),
                HealthReminders.time(c, HealthReminders.Slot.SLEEP));
        binding.chipGroupReadingTypes.setVisibility(binding.switchReadingCheck.isChecked() ? View.VISIBLE : View.GONE);
        boolean cycleOn = binding.switchPeriodComing.isChecked();
        binding.rowFertile.setEnabled(cycleOn);
        binding.switchFertile.setEnabled(cycleOn);
        binding.rowFertile.setAlpha(cycleOn ? 1f : 0.5f);
    }

    private void showTime(MaterialButton button, int reminder, boolean on, LocalTime time) {
        button.setVisibility(on ? View.VISIBLE : View.GONE);
        String clock = DateTimeFormatter.ofPattern(DateFormat.is24HourFormat(requireContext()) ? "HH:mm" : "h:mm a",
                Locale.getDefault()).format(time);
        String at = getString(R.string.settings_remind_at, clock);
        button.setText(at);
        // Said with its reminder: "Doses left today, At 8:00 PM".
        button.setContentDescription(getString(reminder) + ", " + at);
    }

    private void pickTime(HealthReminders.Slot slot, String tag) {
        Context c = requireContext();
        LumenPickers.time(c, getParentFragmentManager(), tag, R.string.settings_remind_time_title,
                HealthReminders.time(c, slot), chosen -> {
                    HealthReminders.setTime(requireContext(), slot, chosen);
                    show();
                });
    }
}
