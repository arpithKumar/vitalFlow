package com.vitalflow.app.backup;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.firebase.auth.FirebaseAuth;
import com.vitalflow.app.data.repository.SyncRepository;

import dagger.hilt.EntryPoint;
import dagger.hilt.InstallIn;
import dagger.hilt.android.EntryPointAccessors;
import dagger.hilt.components.SingletonComponent;

/**
 * Runs a backup at the scheduled time (and from "Back up now" on a notification). Offline, it says
 * so and asks again once the phone is back online; a failure is reported with "Try again".
 */
public class ScheduledBackupWorker extends Worker {

    public ScheduledBackupWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        boolean signedIn = FirebaseAuth.getInstance().getCurrentUser() != null;
        switch (BackupRun.next(signedIn, isOnline(context))) {
            case SKIP:
                return Result.success();
            case WAIT_FOR_NETWORK:
                BackupNotifications.waitingForInternet(context);
                BackupScheduler.askWhenBackOnline(context);
                return Result.success();
            default:
                SyncRepository sync = EntryPointAccessors.fromApplication(context, Deps.class).syncRepository();
                if (sync.syncDataBlocking()) {
                    BackupNotifications.clear(context);
                } else {
                    BackupNotifications.failed(context);
                }
                // Success either way: the next scheduled run tries again; no silent retry loop.
                return Result.success();
        }
    }

    static boolean isOnline(Context context) {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    @EntryPoint
    @InstallIn(SingletonComponent.class)
    public interface Deps {
        SyncRepository syncRepository();
    }
}
