package com.vitalflow.app.widget;

import com.vitalflow.app.data.people.Person;
import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import com.vitalflow.app.R;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.DateKeys;

import dagger.hilt.android.EntryPointAccessors;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** One tap adds 250 ml (through the water widget's action, so both stay in step); shows today's total. */
public class QuickWaterWidgetProvider extends AppWidgetProvider {

    private static final int ADD_REQUEST = 4305;

    // A widget has no screen to cancel the work from; goAsync() bounds it, so its handle is not kept.
    @SuppressLint("CheckResult")
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        PendingResult pending = goAsync();
        Context app = context.getApplicationContext();
        EntryPointAccessors.fromApplication(app, WidgetEntryPoint.class).getAppDao()
                .getDailyHealthSync(Person.YOU, DateKeys.today())
                .map(day -> day.getWaterIntakeMl())
                .defaultIfEmpty(0)
                .subscribeOn(Schedulers.io())
                .doFinally(pending::finish)
                .subscribe(ml -> {
                    for (int id : ids) manager.updateAppWidget(id, views(app, ml));
                }, e -> AppLog.error("QuickWaterWidget", "Widget not updated", e));
    }

    private static RemoteViews views(Context c, int ml) {
        RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.widget_quick_water);
        Intent add = new Intent(c, WaterWidgetProvider.class).setAction(WaterWidgetProvider.ACTION_ADD_WATER);
        rv.setOnClickPendingIntent(R.id.widgetQuickRoot, PendingIntent.getBroadcast(c, ADD_REQUEST, add,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        rv.setTextViewText(R.id.tvQuickTotal, WidgetText.litres(c, ml));
        return rv;
    }
}
