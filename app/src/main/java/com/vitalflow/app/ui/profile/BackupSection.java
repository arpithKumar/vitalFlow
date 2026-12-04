package com.vitalflow.app.ui.profile;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.Toast;

import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import com.vitalflow.app.R;
import com.vitalflow.app.backup.BackupSchedule;
import com.vitalflow.app.backup.BackupScheduler;
import com.vitalflow.app.data.repository.SyncRepository;
import com.vitalflow.app.databinding.FragmentProfileBinding;
import com.vitalflow.app.utils.ConnectionNotice;

import java.text.MessageFormat;
import java.time.LocalTime;
import java.util.Calendar;

/** Cloud backup: the automatic schedule (Off / Daily / Weekly / Monthly at a time), Sync now, and "Last backup". */
final class BackupSection extends ProfileSection {

    private final SyncRepository sync;
    private final Handler handler = new Handler(Looper.getMainLooper());
    /** "Last backup: 5 seconds ago" kept current while the screen is visible. */
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (binding == null) return;
            // Not while a backup runs: that shows its progress ("Syncing: 5 / 20").
            if (binding.cardSync.isClickable()) showLastBackup();
            handler.postDelayed(this, 1000);
        }
    };

    BackupSection(ProfileFragment host, FragmentProfileBinding binding, SyncRepository sync) {
        super(host, binding);
        this.sync = sync;
        Context context = requireContext();
        showChoice(BackupScheduler.frequency(context), BackupScheduler.time(context));
        binding.chipGroupBackup.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            BackupSchedule.Frequency chosen = frequencyFor(ids.get(0));
            if (chosen == BackupScheduler.frequency(context)) return; // restoring the shown state
            BackupScheduler.set(context, chosen, BackupScheduler.time(context));
            showChoice(chosen, BackupScheduler.time(context));
            Toast.makeText(context, getString(R.string.backup_set, labelFor(chosen)), Toast.LENGTH_SHORT).show();
        });
        binding.rowBackupTime.setOnClickListener(v -> pickTime());
        binding.cardSync.setOnClickListener(v -> backUpNow());
    }

    void resume() {
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    void pause() {
        handler.removeCallbacks(tick);
    }

    @Override
    void release() {
        handler.removeCallbacks(tick);
        super.release();
    }

    private void pickTime() {
        Context context = requireContext();
        LocalTime current = BackupScheduler.time(context);
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(DateFormat.is24HourFormat(context) ? TimeFormat.CLOCK_24H : TimeFormat.CLOCK_12H)
                .setHour(current.getHour())
                .setMinute(current.getMinute())
                .setTitleText(R.string.backup_time)
                .build();
        picker.addOnPositiveButtonClickListener(x -> {
            LocalTime chosen = LocalTime.of(picker.getHour(), picker.getMinute());
            BackupScheduler.set(context, BackupScheduler.frequency(context), chosen);
            showChoice(BackupScheduler.frequency(context), chosen);
        });
        picker.show(getParentFragmentManager(), "backup_time");
    }

    private void showChoice(BackupSchedule.Frequency frequency, LocalTime time) {
        if (binding == null) return;
        binding.chipGroupBackup.check(chipFor(frequency));
        boolean on = frequency.isOn();
        binding.rowBackupTime.setVisibility(on ? View.VISIBLE : View.GONE);
        binding.tvBackupHint.setVisibility(on ? View.VISIBLE : View.GONE);
        // In the phone's own style (12- or 24-hour).
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, time.getHour());
        c.set(Calendar.MINUTE, time.getMinute());
        binding.tvBackupTime.setText(DateFormat.getTimeFormat(requireContext()).format(c.getTime()));
    }

    private void backUpNow() {
        if (binding == null) return;
        ConnectionNotice.internetNeeded();
        binding.lottieSync.playAnimation();
        binding.tvSyncStatus.setText("Preparing...");
        binding.cardSync.setClickable(false);
        sync.syncDataToCloud(new SyncRepository.OnSyncListener() {
            @Override
            public void onProgress(int current, int total) {
                if (binding == null) return;
                binding.tvSyncStatus.setText(MessageFormat.format("Syncing: {0} / {1}", current, total));
            }

            @Override
            public void onComplete(boolean success, String message) {
                if (binding == null) return;
                binding.lottieSync.cancelAnimation();
                binding.lottieSync.setProgress(0f);
                binding.cardSync.setClickable(true);
                if (success) {
                    showLastBackup(); // SyncRepository saved the time of this backup
                    Toast.makeText(getContext(), "Backup Complete!", Toast.LENGTH_SHORT).show();
                } else {
                    binding.tvSyncStatus.setText("Failed: " + message);
                    Toast.makeText(getContext(), "Error: " + message, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void showLastBackup() {
        if (binding == null) return;
        long last = prefs.getLong(SyncRepository.KEY_LAST_BACKUP, 0);
        if (last == 0) {
            binding.tvSyncStatus.setText(R.string.backup_last_never);
        } else {
            CharSequence ago = DateUtils.getRelativeTimeSpanString(last, System.currentTimeMillis(), DateUtils.SECOND_IN_MILLIS);
            binding.tvSyncStatus.setText(getString(R.string.backup_last, ago));
        }
    }

    private static int chipFor(BackupSchedule.Frequency f) {
        return switch (f) {
            case DAILY -> R.id.chipBackupDaily;
            case WEEKLY -> R.id.chipBackupWeekly;
            case MONTHLY -> R.id.chipBackupMonthly;
            default -> R.id.chipBackupOff;
        };
    }

    private static BackupSchedule.Frequency frequencyFor(int chipId) {
        if (chipId == R.id.chipBackupDaily) return BackupSchedule.Frequency.DAILY;
        if (chipId == R.id.chipBackupWeekly) return BackupSchedule.Frequency.WEEKLY;
        if (chipId == R.id.chipBackupMonthly) return BackupSchedule.Frequency.MONTHLY;
        return BackupSchedule.Frequency.OFF;
    }

    private String labelFor(BackupSchedule.Frequency f) {
        return getString(switch (f) {
            case DAILY -> R.string.backup_daily;
            case WEEKLY -> R.string.backup_weekly;
            case MONTHLY -> R.string.backup_monthly;
            default -> R.string.backup_off;
        });
    }
}
