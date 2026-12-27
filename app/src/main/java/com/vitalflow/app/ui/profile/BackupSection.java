package com.vitalflow.app.ui.profile;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.view.View;

import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.vitalflow.app.R;
import com.vitalflow.app.utils.WidgetUpdateHelper;
import com.vitalflow.app.ui.lumen.LumenPickers;
import com.vitalflow.app.backup.BackupSchedule;
import com.vitalflow.app.backup.BackupScheduler;
import com.vitalflow.app.data.repository.SyncRepository;
import com.vitalflow.app.databinding.FragmentProfileBinding;
import com.vitalflow.app.utils.ConnectionNotice;

import java.time.LocalTime;
import java.util.Calendar;

/**
 * Cloud backup: the automatic schedule (Off / Daily / Weekly / Monthly at a time), Back up now with
 * "Last backup", and Restore from cloud.
 */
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
        binding.btnBackupFrequency.setOnClickListener(v -> chooseFrequency());
        binding.rowBackupSchedule.setOnClickListener(v -> chooseFrequency());
        binding.rowBackupTime.setOnClickListener(v -> pickTime());
        binding.cardSync.setOnClickListener(v -> backUpNow());
        binding.cardRestoreCloud.setOnClickListener(v -> restoreFromCloud());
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

    /** Off / Daily / Weekly / Monthly, chosen like the theme. */
    private void chooseFrequency() {
        if (binding == null) return;
        Context context = requireContext();
        BackupSchedule.Frequency[] all = BackupSchedule.Frequency.values();
        String[] labels = new String[all.length];
        for (int i = 0; i < all.length; i++) labels[i] = labelFor(all[i]);
        int current = BackupScheduler.frequency(context).ordinal();
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.backup_automatic)
                .setSingleChoiceItems(labels, current, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == current) return;
                    BackupSchedule.Frequency chosen = all[which];
                    BackupScheduler.set(context, chosen, BackupScheduler.time(context));
                    showChoice(chosen, BackupScheduler.time(context));
                    Toast.makeText(context, getString(R.string.backup_set, labelFor(chosen)), Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void pickTime() {
        Context context = requireContext();
        LumenPickers.time(context, getParentFragmentManager(), "backup_time", R.string.backup_time,
                BackupScheduler.time(context), chosen -> {
                    BackupScheduler.set(context, BackupScheduler.frequency(context), chosen);
                    showChoice(BackupScheduler.frequency(context), chosen);
                });
    }

    private void showChoice(BackupSchedule.Frequency frequency, LocalTime time) {
        if (binding == null) return;
        binding.btnBackupFrequency.setText(labelFor(frequency));
        binding.rowBackupSchedule.setContentDescription(getString(R.string.backup_set, labelFor(frequency)));
        boolean on = frequency.isOn();
        binding.rowBackupTime.setVisibility(on ? View.VISIBLE : View.GONE);
        binding.tvBackupHint.setText(R.string.backup_time_hint);
        // In the phone's own style (12- or 24-hour).
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, time.getHour());
        c.set(Calendar.MINUTE, time.getMinute());
        binding.tvBackupTime.setText(DateFormat.getTimeFormat(requireContext()).format(c.getTime()));
    }

    private void backUpNow() {
        if (binding == null) return;
        ConnectionNotice.internetNeeded();
        binding.progressSync.setVisibility(View.VISIBLE);
        binding.tvSyncStatus.setText(R.string.settings_sync_preparing);
        binding.cardSync.setClickable(false);
        binding.cardRestoreCloud.setClickable(false);
        sync.syncDataToCloud(new SyncRepository.OnSyncListener() {
            @Override
            public void onProgress(int current, int total) {
                if (binding == null) return;
                binding.tvSyncStatus.setText(getString(R.string.settings_sync_progress, current, total));
            }

            @Override
            public void onComplete(boolean success, String message) {
                if (binding == null) return;
                binding.progressSync.setVisibility(View.GONE);
                binding.cardSync.setClickable(true);
                binding.cardRestoreCloud.setClickable(true);
                if (success) {
                    showLastBackup(); // SyncRepository saved the time of this backup
                    Toast.makeText(getContext(), R.string.settings_sync_done, Toast.LENGTH_SHORT).show();
                } else {
                    binding.tvSyncStatus.setText(getString(R.string.settings_sync_failed, message));
                }
            }
        });
    }

    /** Brings back everything in the backup; the row shows progress, a message says how it went. */
    private void restoreFromCloud() {
        if (binding == null) return;
        Context context = requireContext();
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            Toast.makeText(context, R.string.settings_restore_cloud_signed_out, Toast.LENGTH_SHORT).show();
            return;
        }
        ConnectionNotice.internetNeeded();
        setRestoring(true);
        sync.restoreFromCloud(new SyncRepository.OnRestoreListener() {
            @Override
            public void onProgress(int current, int total) {
                if (binding == null) return;
                binding.tvRestoreCloudStatus.setText(getString(R.string.settings_restore_cloud_working, current, total));
            }

            @Override
            public void onRestored(int restored) {
                if (binding == null) return;
                setRestoring(false);
                showLastBackup();
                WidgetUpdateHelper.updateWidgets(context);
                Toast.makeText(context, restored == 0 ? getString(R.string.settings_restore_cloud_nothing)
                        : context.getResources().getQuantityString(R.plurals.settings_restore_cloud_done, restored, restored),
                        Toast.LENGTH_LONG).show();
            }

            @Override
            public void onFailed() {
                if (binding == null) return;
                setRestoring(false);
                Toast.makeText(context, R.string.settings_restore_cloud_failed, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void setRestoring(boolean restoring) {
        binding.progressRestoreCloud.setVisibility(restoring ? View.VISIBLE : View.GONE);
        binding.imgRestoreCloudArrow.setVisibility(restoring ? View.GONE : View.VISIBLE);
        binding.cardRestoreCloud.setClickable(!restoring);
        binding.cardSync.setClickable(!restoring);
        if (!restoring) binding.tvRestoreCloudStatus.setText(R.string.settings_restore_cloud_summary);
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

    private String labelFor(BackupSchedule.Frequency f) {
        return getString(switch (f) {
            case DAILY -> R.string.backup_daily;
            case WEEKLY -> R.string.backup_weekly;
            case MONTHLY -> R.string.backup_monthly;
            default -> R.string.backup_off;
        });
    }
}
