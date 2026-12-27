package com.vitalflow.app.backup;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.firebase.auth.FirebaseAuth;

/**
 * Wakes at the backup time chosen in Settings: sets the next one, then queues the backup itself
 * ({@link BackupUploadWorker}, which waits for internet). Offline, it also tells the person the
 * backup will run once they are back online.
 */
public class ScheduledBackupWorker extends Worker {

    public ScheduledBackupWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        BackupScheduler.scheduleNext(context);
        boolean signedIn = FirebaseAuth.getInstance().getCurrentUser() != null;
        switch (BackupRun.next(signedIn, isOnline(context))) {
            case SKIP:
                return Result.success();
            case WAIT_FOR_NETWORK:
                BackupNotifications.waitingForInternet(context);
                BackupScheduler.backUpNow(context);
                return Result.success();
            default:
                BackupScheduler.backUpNow(context);
                return Result.success();
        }
    }

    static boolean isOnline(Context context) {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }
}
