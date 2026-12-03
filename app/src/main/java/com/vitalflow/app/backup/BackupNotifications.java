package com.vitalflow.app.backup;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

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
                .setContentTitle("Backup waiting for internet")
                .setStyle(new NotificationCompat.BigTextStyle().bigText(
                        "Your scheduled backup didn't run because there was no connection. "
                                + "We'll let you know when you're back online.")));
    }

    /** Back online after a missed backup: ask first, as the person asked for. */
    static void backOnline(Context context) {
        post(context, base(context)
                .setContentTitle("You're back online")
                .setStyle(new NotificationCompat.BigTextStyle().bigText(
                        "Your data hasn't been backed up since the scheduled time. Back it up now?"))
                .addAction(0, "Back up now", action(context, BackupActionReceiver.ACTION_BACK_UP_NOW))
                .addAction(0, "Later", action(context, BackupActionReceiver.ACTION_LATER)));
    }

    /** The backup started but didn't finish. */
    static void failed(Context context) {
        post(context, base(context)
                .setContentTitle("Backup didn't finish")
                .setStyle(new NotificationCompat.BigTextStyle().bigText(
                        "Something went wrong while backing up. Your data is safe on this phone."))
                .addAction(0, "Try again", action(context, BackupActionReceiver.ACTION_BACK_UP_NOW)));
    }

    static void clear(Context context) {
        NotificationManagerCompat.from(context).cancel(ID);
    }

    private static NotificationCompat.Builder base(Context context) {
        return new NotificationCompat.Builder(context, NotificationChannels.BACKUP.id)
                .setSmallIcon(R.drawable.ic_cloud)
                .setColor(ContextCompat.getColor(context, R.color.primary))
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
