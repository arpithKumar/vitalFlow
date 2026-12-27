package com.vitalflow.app.backup;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.firebase.auth.FirebaseAuth;
import com.vitalflow.app.data.repository.SyncRepository;
import com.vitalflow.app.utils.AppLog;

import dagger.hilt.EntryPoint;
import dagger.hilt.InstallIn;
import dagger.hilt.android.EntryPointAccessors;
import dagger.hilt.components.SingletonComponent;

/**
 * Backs up to the cloud. It is queued with "needs internet", so Android lets it use the network
 * even in the background (and holds it until the phone is online). A backup that doesn't finish is
 * tried again a few minutes later; only the last failure is reported.
 */
public class BackupUploadWorker extends Worker {

    private static final String TAG = "BackupUpload";

    public BackupUploadWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return Result.success();
        SyncRepository sync = EntryPointAccessors.fromApplication(context, Deps.class).syncRepository();
        if (sync.syncDataBlocking()) {
            BackupNotifications.clear(context);
            return Result.success();
        }
        int attempt = getRunAttemptCount();
        if (BackupRun.afterFailure(attempt) == BackupRun.AfterFailure.RETRY) {
            AppLog.warn(TAG, "Backup didn't finish, trying again (attempt " + (attempt + 1) + ")");
            return Result.retry();
        }
        BackupNotifications.failed(context);
        return Result.success();
    }

    @EntryPoint
    @InstallIn(SingletonComponent.class)
    public interface Deps {
        SyncRepository syncRepository();
    }
}
