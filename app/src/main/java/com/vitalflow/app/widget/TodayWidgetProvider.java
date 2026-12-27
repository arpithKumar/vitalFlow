package com.vitalflow.app.widget;

import android.annotation.SuppressLint;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.view.View;
import android.widget.RemoteViews;

import androidx.core.content.ContextCompat;

import com.vitalflow.app.R;
import com.vitalflow.app.data.account.FocusAreas;
import com.vitalflow.app.data.account.FocusChoice;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.people.Person;
import com.vitalflow.app.ui.home.NextDose;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.NotificationHelper;

import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

import dagger.hilt.android.EntryPointAccessors;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Water, steps, sleep and the next dose, as on Home; each figure opens its screen.
 */
public class TodayWidgetProvider extends AppWidgetProvider {

    private static final int OPEN_HOME_REQUEST = 4303;
    private static final int OPEN_MEDS_REQUEST = 4304;

    private record Today(DailyHealth day, NextDose.Result next) {
    }

    // A widget has no screen to cancel the work from; goAsync() bounds it, so its handle is not kept.
    @SuppressLint("CheckResult")
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        PendingResult pending = goAsync();
        Context app = context.getApplicationContext();
        AppDao dao = EntryPointAccessors.fromApplication(app, WidgetEntryPoint.class).getAppDao();
        String today = DateKeys.today();
        Single.zip(
                        dao.getDailyHealthSync(Person.YOU, today).defaultIfEmpty(new DailyHealth(today, 0, 2000, 0, "0h", 0)),
                        dao.getMedicationsSync(Person.YOU).map(meds -> NextDose.of(meds, LocalDateTime.now())),
                        Today::new)
                .subscribeOn(Schedulers.io())
                .doFinally(pending::finish)
                .subscribe(t -> {
                    for (int id : ids) manager.updateAppWidget(id, views(app, t));
                }, e -> AppLog.error("TodayWidget", "Widget not updated", e));
    }

    private static RemoteViews views(Context c, Today t) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_today);
        android.app.PendingIntent home = NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_HOME, OPEN_HOME_REQUEST);
        rv.setOnClickPendingIntent(R.id.widgetTodayRoot, home);
        rv.setOnClickPendingIntent(R.id.todayWater, home);
        rv.setOnClickPendingIntent(R.id.todaySteps, home);
        rv.setOnClickPendingIntent(R.id.todaySleep, home);
        rv.setOnClickPendingIntent(R.id.todayDose,
                NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_MEDS, OPEN_MEDS_REQUEST));

        rv.setTextViewText(R.id.todayWaterValue, WidgetText.litres(c, t.day().getWaterIntakeMl()));
        rv.setTextViewText(R.id.todayStepsValue, NumberFormat.getIntegerInstance().format(t.day().getStepCount()));
        rv.setTextViewText(R.id.todaySleepValue, WidgetText.sleep(c, t.day().getSleepDuration()));

        String dose;
        boolean overdue = false;
        switch (t.next().kind()) {
            case NEXT, OVERDUE -> {
                dose = t.next().time().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
                overdue = t.next().kind() == NextDose.Kind.OVERDUE;
            }
            case ALL_DONE -> dose = c.getString(R.string.widget_done);
            default -> dose = c.getString(R.string.widget_none);
        }
        rv.setTextViewText(R.id.todayDoseValue, dose);
        // Areas turned off in Settings › Focus areas leave the widget (water is always on).
        com.vitalflow.app.data.account.FocusChoice focus = FocusAreas.read(c);
        rv.setViewVisibility(R.id.todaySteps, focus.has(FocusChoice.STEPS) ? android.view.View.VISIBLE : View.GONE);
        rv.setViewVisibility(R.id.todaySleep, focus.has(FocusChoice.SLEEP) ? android.view.View.VISIBLE : View.GONE);
        rv.setViewVisibility(R.id.todayDose, focus.has(FocusChoice.MEDICINES) ? android.view.View.VISIBLE : View.GONE);
        rv.setTextColor(R.id.todayDoseValue, ContextCompat.getColor(c, overdue ? R.color.lumen_signal_text : R.color.lumen_ink));
        return rv;
    }
}
