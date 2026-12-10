package com.vitalflow.app.backup;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.core.app.NotificationManagerCompat;

import com.vitalflow.app.R;
import com.vitalflow.app.utils.NotificationChannels;
import com.vitalflow.app.utils.NotificationHelper;

/** The three backup messages from the approved design. They replace each other (one id). */
final class BackupNotifications {

    static final int ID = 4100;

    private BackupNotifications() {
    }

    /** The scheduled backup couldn't run because the phone was offline. */
    static void waitingForInternet(Context context) {
        post(context, base(context)
                .setContentTitle(context.getString(R.string.notif_backup_waiting_title))
                .setStyle(new NotificationCompat.BigTextStyle().bigText(
                        context.getString(R.string.notif_backup_waiting_body))));
    }

    /** Back online after a missed backup: ask first, as the person asked for. */
    static void backOnline(Context context) {
        post(context, base(context)
                .setContentTitle(context.getString(R.string.notif_backup_online_title))
                .setStyle(new NotificationCompat.BigTextStyle().bigText(
                        context.getString(R.string.notif_backup_online_body)))
                .addAction(R.drawable.ic_tb_cloud, context.getString(R.string.notif_backup_now), action(context, BackupActionReceiver.ACTION_BACK_UP_NOW))
                .addAction(0, context.getString(R.string.notif_backup_later), action(context, BackupActionReceiver.ACTION_LATER)));
    }

    /** The backup started but didn't finish. */
    static void failed(Context context) {
        post(context, base(context)
                .setContentTitle(context.getString(R.string.notif_backup_failed_title))
                .setStyle(new NotificationCompat.BigTextStyle().bigText(
                        context.getString(R.string.notif_backup_failed_body)))
                .addAction(R.drawable.ic_tb_refresh, context.getString(R.string.notif_backup_retry), action(context, BackupActionReceiver.ACTION_BACK_UP_NOW)));
    }

    static void clear(Context context) {
        NotificationManagerCompat.from(context).cancel(ID);
    }

    private static NotificationCompat.Builder base(Context context) {
        return NotificationHelper.lumen(context, NotificationChannels.BACKUP.id, R.color.lumen_action)
                .setContentIntent(NotificationHelper.getDeepLinkIntent(context, NotificationHelper.DEST_HOME, ID))
                .setAutoCancel(true)
                .setOnlyAlertOnce(true);
    }

    private static PendingIntent action(Context context, String action) {
        Intent intent = new Intent(context, BackupActionReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(context, action.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void post(Context context, NotificationCompat.Builder builder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return; // notifications are off for the app; the Settings card still shows the last backup
        }
        NotificationManagerCompat.from(context).notify(ID, builder.build());
    }
}
