package com.vitalflow.app.reminders;

import com.vitalflow.app.data.people.Person;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import androidx.core.app.NotificationManagerCompat;

import com.vitalflow.app.R;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.WidgetUpdateHelper;
import com.vitalflow.app.widget.WidgetEntryPoint;

import dagger.hilt.android.EntryPointAccessors;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Buttons on the health reminders: "It started" / "Log period" logs today as a period day (medium
 * flow, keeping any symptoms already logged), "Not yet" / "Later" just close the reminder.
 */
public class HealthReminderReceiver extends BroadcastReceiver {

    static final String ACTION_LOG_PERIOD = "com.vitalflow.app.HEALTH_LOG_PERIOD";
    static final String ACTION_DISMISS = "com.vitalflow.app.HEALTH_DISMISS";
    private static final String EXTRA_ID = "notification_id";
    private static final int MEDIUM_FLOW = 2;

    static PendingIntent logPeriod(Context c) {
        return PendingIntent.getBroadcast(c, HealthReminderWorker.ID_CYCLE,
                HealthReminderWorker.intent(c, ACTION_LOG_PERIOD),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent dismiss(Context c, int notificationId) {
        return PendingIntent.getBroadcast(c, notificationId + 100,
                HealthReminderWorker.intent(c, ACTION_DISMISS).putExtra(EXTRA_ID, notificationId),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (ACTION_DISMISS.equals(action)) {
            NotificationManagerCompat.from(context).cancel(intent.getIntExtra(EXTRA_ID, 0));
            return;
        }
        if (!ACTION_LOG_PERIOD.equals(action)) return;
        NotificationManagerCompat.from(context).cancel(HealthReminderWorker.ID_CYCLE);
        PendingResult pending = goAsync();
        AppDao dao = EntryPointAccessors.fromApplication(context, WidgetEntryPoint.class).getAppDao();
        String today = DateKeys.today();
        @SuppressWarnings("unused")
        Disposable d = dao.getAllLogsSync(Person.YOU)
                .flatMapCompletable(logs -> {
                    String symptoms = "";
                    for (PeriodLog log : logs) if (today.equals(log.date) && log.symptoms != null) symptoms = log.symptoms;
                    return dao.insertPeriodLog(new PeriodLog(today, true, MEDIUM_FLOW, symptoms));
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .doFinally(pending::finish)
                .subscribe(() -> {
                    WidgetUpdateHelper.updateWidgets(context);
                    Toast.makeText(context, R.string.notif_cycle_logged, Toast.LENGTH_SHORT).show();
                }, e -> AppLog.error("HealthReminders", "Period not logged from the reminder", e));
    }
}
