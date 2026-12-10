package com.vitalflow.app.utils;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.vitalflow.app.R;
import com.vitalflow.app.receivers.WaterActionReceiver;

public class ReminderWorker extends Worker {

    public ReminderWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        sendNotification();
        return Result.success();
    }

    private void sendNotification() {
        Context context = getApplicationContext();
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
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

        manager.notify(notificationId, builder.build());
    }
}