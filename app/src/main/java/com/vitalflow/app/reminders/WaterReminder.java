package com.vitalflow.app.reminders;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationCompat;

import com.vitalflow.app.R;
import com.vitalflow.app.receivers.WaterActionReceiver;
import com.vitalflow.app.utils.NotificationHelper;

/** "Time for water" with a "+250 ml" button, every chosen interval except overnight ({@link ReminderAlarms}). */
final class WaterReminder {

    private WaterReminder() {
    }

    static void show(Context context) {
        int notificationId = 1;

        PendingIntent appPendingIntent = NotificationHelper.getDeepLinkIntent(
                context, NotificationHelper.DEST_HOME, 30);

        // "+250 ml" from the notification itself
        Intent actionIntent = new Intent(context, WaterActionReceiver.class);
        actionIntent.setAction("ACTION_ADD_WATER");
        actionIntent.putExtra("amount", 250);
        actionIntent.putExtra("notification_id", notificationId);

        PendingIntent actionPendingIntent = PendingIntent.getBroadcast(
                context,
                1,
                actionIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = NotificationHelper.lumen(context, NotificationHelper.CHANNEL_ID_WATER, R.color.lumen_hue_blue)
                .setContentTitle(context.getString(R.string.notif_water_title))
                .setContentText(context.getString(R.string.notif_water_body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(appPendingIntent)
                .addAction(R.drawable.ic_tb_droplet, context.getString(R.string.notif_water_add), actionPendingIntent);

        NotificationHelper.post(context, notificationId, builder);
    }
}
