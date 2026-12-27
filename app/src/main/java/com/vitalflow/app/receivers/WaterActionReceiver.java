package com.vitalflow.app.receivers;

import com.vitalflow.app.data.people.Person;
import com.vitalflow.app.utils.Goals;
import com.vitalflow.app.R;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import androidx.core.app.NotificationManagerCompat;

import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.utils.WidgetUpdateHelper;


import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.schedulers.Schedulers;

@AndroidEntryPoint
public class WaterActionReceiver extends BroadcastReceiver {

    @Inject
    AppDao appDao;

    @SuppressLint("CheckResult")
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;

        if ("ACTION_ADD_WATER".equals(intent.getAction())) {
            // 1. Get Extras
            int amountToAdd = intent.getIntExtra("amount", 250);
            int notificationId = intent.getIntExtra("notification_id", 1);
            // Keeps the receiver alive for the database write.
            final PendingResult pendingResult = goAsync();

            // One statement, so water logged elsewhere at the same moment is added, not overwritten.
            appDao.addWater(Person.YOU, DateKeys.today(), amountToAdd, Goals.water(context), System.currentTimeMillis())
                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread())
                    .subscribe(() -> {
                        // SUCCESS
                        WidgetUpdateHelper.updateWidgets(context);
                        NotificationManagerCompat.from(context).cancel(notificationId);
                        Toast.makeText(context, context.getString(R.string.notif_water_added, amountToAdd), Toast.LENGTH_SHORT).show();
                        pendingResult.finish(); // CRITICAL: End async
                    }, throwable -> {
                        // ERROR
                        AppLog.error("WaterAction", "Water not logged from the notification", throwable);
                        pendingResult.finish(); // CRITICAL: End async even on error
                    });
        }
    }
}