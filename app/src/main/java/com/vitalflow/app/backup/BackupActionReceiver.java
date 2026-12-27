package com.vitalflow.app.backup;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The "Try again" button on the backup notification. */
public class BackupActionReceiver extends BroadcastReceiver {

    static final String ACTION_BACK_UP_NOW = "com.vitalflow.app.backup.BACK_UP_NOW";

    @Override
    public void onReceive(Context context, Intent intent) {
        BackupNotifications.clear(context);
        if (ACTION_BACK_UP_NOW.equals(intent.getAction())) BackupScheduler.backUpNow(context);
    }
}
