package com.vitalflow.app.ui.fitness;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.R;
import com.vitalflow.app.data.fitness.FitnessSettings;
import com.vitalflow.app.data.fitness.Units;
import com.vitalflow.app.data.fitness.WorkoutReminderRule;
import com.vitalflow.app.databinding.FragmentFitnessSettingsBinding;
import com.vitalflow.app.reminders.WorkoutReminders;
import com.vitalflow.app.ui.meds.ExactAlarmSheet;
import com.vitalflow.app.ui.lumen.LumenPickers;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.ui.profile.SwitchRow;
import com.vitalflow.app.utils.UiUtils;
import com.vitalflow.app.workers.HealthSyncWorker;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/** Fitness settings: weekly goal, kg/lb, rest, Health Connect workouts and the workout reminder. */
@AndroidEntryPoint
public class FitnessSettingsFragment extends Fragment {

    private static final String TAG_TIME = "fitness_reminder_time";
    private static final int[] REST = {45, 60, 90, 120, 150, 180, 240};

    @Inject FitnessSettings settings;

    @Nullable private FragmentFitnessSettingsBinding binding;
    @Nullable private ActivityResultLauncher<String> notificationPermission;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.drillDown(this);
        notificationPermission = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            setReminder(granted);
            if (!granted && binding != null) {
                UiUtils.showCustomSnackbar(binding.getRoot(), requireContext(), getString(R.string.fitness_reminder_needs_notifications),
                        ContextCompat.getColor(requireContext(), R.color.lumen_ink),
                        ContextCompat.getColor(requireContext(), R.color.lumen_paper), R.drawable.ic_tb_bell, null, null);
            }
        });
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentFitnessSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        FragmentFitnessSettingsBinding b = binding;
        if (b == null) return;
        LumenPickers.dropStale(getChildFragmentManager(), TAG_TIME);
        FitnessPage.fit(b.getRoot(), b.settingsContent);
        FitnessPage.header(this, b.header, getString(R.string.fitness_settings_title));
        b.rowGoal.setOnClickListener(v -> pickGoal());
        b.rowUnits.setOnClickListener(v -> pickUnits());
        b.rowRest.setOnClickListener(v -> pickRest());
        b.rowReminderDays.setOnClickListener(v -> pickDays());
        b.rowReminderTime.setOnClickListener(v -> {
            int m = settings.reminderTime();
            LumenPickers.time(requireContext(), getChildFragmentManager(), TAG_TIME, R.string.fitness_reminder_time,
                    LocalTime.of(m / 60, m % 60), t -> {
                        settings.setReminderTime(t.getHour() * 60 + t.getMinute());
                        WorkoutReminders.changed(requireContext());
                        render();
                    });
        });
        b.btnFocusAreas.setOnClickListener(v -> NavHostFragment.findNavController(this).navigate(R.id.focusAreasFragment));

        b.switchHc.setChecked(settings.healthConnectWorkouts());
        SwitchRow.bind(b.rowHc, b.switchHc);
        b.switchHc.setOnCheckedChangeListener((s, on) -> {
            settings.setHealthConnectWorkouts(on);
            if (on) HealthSyncWorker.schedule(requireContext());
        });
        b.switchReminder.setChecked(settings.reminderOn());
        SwitchRow.bind(b.rowReminder, b.switchReminder);
        b.switchReminder.setOnCheckedChangeListener((s, on) -> {
            if (on && !canNotify()) {
                askToNotify();
                return;
            }
            setReminder(on);
        });
        render();
    }

    private boolean canNotify() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Only reached on Android 13 and later. */
    @SuppressLint("InlinedApi")
    private void askToNotify() {
        if (notificationPermission != null) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
    }

    private void setReminder(boolean on) {
        settings.setReminderOn(on);
        if (binding != null && binding.switchReminder.isChecked() != on) binding.switchReminder.setChecked(on);
        WorkoutReminders.changed(requireContext());
        // On time only with "Alarms & reminders" (Android 12+): asked once.
        if (on) ExactAlarmSheet.askOnce(getChildFragmentManager(), requireContext());
        render();
    }

    private void render() {
        FragmentFitnessSettingsBinding b = binding;
        if (b == null) return;
        int goal = settings.weekGoal();
        b.tvGoal.setText(getResources().getQuantityString(R.plurals.fitness_goal_summary, goal, goal));
        b.tvUnits.setText(Units.LB.equals(settings.units()) ? R.string.fitness_unit_lb : R.string.fitness_unit_kg);
        b.tvRest.setText(getString(R.string.fitness_rest_summary, FitnessFormat.clock(settings.restSeconds())));
        b.tvHc.setText(R.string.fitness_hc_summary);
        boolean on = settings.reminderOn();
        String days = daysLabel(WorkoutReminderRule.days(settings.reminderDays()));
        String time = timeLabel();
        b.tvReminder.setText(on ? getString(R.string.fitness_reminder_summary, days, time) : getString(R.string.fitness_reminder_off));
        b.tvReminderDays.setText(days);
        b.tvReminderTime.setText(time);
        b.rowReminderDays.setVisibility(on ? View.VISIBLE : View.GONE);
        b.rowReminderTime.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    private String timeLabel() {
        int m = settings.reminderTime();
        String pattern = DateFormat.is24HourFormat(requireContext()) ? "HH:mm" : "h:mm a";
        return LocalTime.of(m / 60, m % 60).format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()));
    }

    private static String daysLabel(Set<DayOfWeek> days) {
        List<String> names = new ArrayList<>();
        for (DayOfWeek d : EnumSet.allOf(DayOfWeek.class)) {
            if (days.contains(d)) names.add(d.getDisplayName(TextStyle.SHORT, Locale.getDefault()));
        }
        return String.join(", ", names);
    }

    private void pickGoal() {
        String[] items = new String[7];
        for (int i = 0; i < 7; i++) items[i] = getResources().getQuantityString(R.plurals.fitness_goal_summary, i + 1, i + 1);
        new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_VitalFlow_Dialog)
                .setTitle(R.string.fitness_goal)
                .setSingleChoiceItems(items, settings.weekGoal() - 1, (d, which) -> {
                    settings.setWeekGoal(which + 1);
                    render();
                    d.dismiss();
                })
                .setNegativeButton(R.string.fitness_cancel, null)
                .show();
    }

    private void pickUnits() {
        String[] items = {getString(R.string.fitness_unit_kg), getString(R.string.fitness_unit_lb)};
        new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_VitalFlow_Dialog)
                .setTitle(R.string.fitness_units)
                .setSingleChoiceItems(items, Units.LB.equals(settings.units()) ? 1 : 0, (d, which) -> {
                    settings.setUnits(which == 1 ? Units.LB : Units.KG);
                    render();
                    d.dismiss();
                })
                .setNegativeButton(R.string.fitness_cancel, null)
                .show();
    }

    private void pickRest() {
        String[] items = new String[REST.length];
        int checked = 0;
        for (int i = 0; i < REST.length; i++) {
            items[i] = FitnessFormat.clock(REST[i]);
            if (REST[i] == settings.restSeconds()) checked = i;
        }
        new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_VitalFlow_Dialog)
                .setTitle(R.string.fitness_rest_default)
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    settings.setRestSeconds(REST[which]);
                    render();
                    d.dismiss();
                })
                .setNegativeButton(R.string.fitness_cancel, null)
                .show();
    }

    private void pickDays() {
        DayOfWeek[] all = DayOfWeek.values();
        String[] items = new String[all.length];
        boolean[] checked = new boolean[all.length];
        Set<DayOfWeek> now = WorkoutReminderRule.days(settings.reminderDays());
        for (int i = 0; i < all.length; i++) {
            items[i] = all[i].getDisplayName(TextStyle.FULL, Locale.getDefault());
            checked[i] = now.contains(all[i]);
        }
        new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_VitalFlow_Dialog)
                .setTitle(R.string.fitness_reminder_days)
                .setMultiChoiceItems(items, checked, (d, which, on) -> checked[which] = on)
                .setNegativeButton(R.string.fitness_cancel, null)
                .setPositiveButton(R.string.fitness_save, (d, w) -> {
                    Set<DayOfWeek> picked = EnumSet.noneOf(DayOfWeek.class);
                    for (int i = 0; i < all.length; i++) if (checked[i]) picked.add(all[i]);
                    if (picked.isEmpty()) return; // at least one day; turn the reminder off instead
                    settings.setReminderDays(WorkoutReminderRule.store(picked));
                    WorkoutReminders.changed(requireContext());
                    render();
                })
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
