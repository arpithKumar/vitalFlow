package com.vitalflow.app.backup;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The buttons on backup notifications: "Back up now" / "Try again", and "Later". */
public class BackupActionReceiver extends BroadcastReceiver {

    static final String ACTION_BACK_UP_NOW = "com.vitalflow.app.backup.BACK_UP_NOW";
    static final String ACTION_LATER = "com.vitalflow.app.backup.LATER";

    @Override
    public void onReceive(Context context, Intent intent) {
        BackupNotifications.clear(context);
        if (ACTION_BACK_UP_NOW.equals(intent.getAction())) BackupScheduler.backUpNow(context);
    }
}
