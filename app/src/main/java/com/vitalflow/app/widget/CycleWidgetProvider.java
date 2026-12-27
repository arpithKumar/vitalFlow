package com.vitalflow.app.widget;

import com.vitalflow.app.data.people.Person;
import android.annotation.SuppressLint;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;

import com.vitalflow.app.R;
import com.vitalflow.app.ui.period.CyclePrediction;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.NotificationHelper;

import java.time.LocalDate;

import dagger.hilt.android.EntryPointAccessors;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** Today's day of the cycle and the next period, as the Cycle screen predicts them. */
public class CycleWidgetProvider extends AppWidgetProvider {

    private static final int OPEN_CYCLE_REQUEST = 4302;

    // A widget has no screen to cancel the work from; goAsync() bounds it, so its handle is not kept.
    @SuppressLint("CheckResult")
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        PendingResult pending = goAsync();
        Context app = context.getApplicationContext();
        EntryPointAccessors.fromApplication(app, WidgetEntryPoint.class).getAppDao()
                .getAllLogsSync(Person.YOU)
                .map(logs -> CyclePrediction.glance(logs, LocalDate.now()))
                .subscribeOn(Schedulers.io())
                .doFinally(pending::finish)
                .subscribe(glance -> {
                    for (int id : ids) manager.updateAppWidget(id, views(app, glance));
                }, e -> AppLog.error("CycleWidget", "Widget not updated", e));
    }

    private static RemoteViews views(Context c, CyclePrediction.Glance g) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_cycle);
        rv.setOnClickPendingIntent(R.id.widgetCycleRoot,
                NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_PERIOD, OPEN_CYCLE_REQUEST));
        // Cycle turned off in Settings › Focus areas: say so; a tap opens Focus areas to turn it on.
        if (!com.vitalflow.app.data.account.FocusAreas.read(c).has(com.vitalflow.app.data.account.FocusChoice.CYCLE)) {
            rv.setTextViewText(R.id.tvWidgetCycleDay, c.getString(R.string.widget_cycle_off_title));
            rv.setTextViewText(R.id.tvWidgetCycleNext, c.getString(R.string.widget_area_off_body));
            return rv;
        }
        if (g.day() == null || g.daysUntilNext() == null) {
            rv.setTextViewText(R.id.tvWidgetCycleDay, c.getString(R.string.widget_cycle_none_title));
            rv.setTextViewText(R.id.tvWidgetCycleNext, c.getString(R.string.widget_cycle_none_body));
            return rv;
        }
        int until = g.daysUntilNext().intValue();
        String next;
        if (until > 0) next = c.getResources().getQuantityString(R.plurals.widget_period_in, until, until);
        else if (until == 0) next = c.getString(R.string.widget_period_today);
        else next = c.getResources().getQuantityString(R.plurals.widget_period_late, -until, -until);
        rv.setTextViewText(R.id.tvWidgetCycleDay, c.getString(R.string.widget_cycle_day, g.day()));
        rv.setTextViewText(R.id.tvWidgetCycleNext, next);
        return rv;
    }
}
