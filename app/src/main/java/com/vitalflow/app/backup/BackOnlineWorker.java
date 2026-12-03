package com.vitalflow.app.backup;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/** Runs once the phone is back online after a missed backup, and asks whether to back up now. */
public class BackOnlineWorker extends Worker {

    public BackOnlineWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        BackupNotifications.backOnline(getApplicationContext());
        return Result.success();
    }
}
