package com.vitalflow.app.widget;

import android.annotation.SuppressLint;
import java.time.LocalDateTime;
import io.reactivex.rxjava3.schedulers.Schedulers;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.ui.home.NextDose;
import java.time.format.FormatStyle;
import java.time.format.DateTimeFormatter;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import com.vitalflow.app.R;
import com.vitalflow.app.data.dao.AppDao;


import dagger.hilt.EntryPoint;
import dagger.hilt.InstallIn;
import dagger.hilt.android.EntryPointAccessors;
import dagger.hilt.components.SingletonComponent;

public class MedWidgetProvider extends AppWidgetProvider {

    @EntryPoint
    @InstallIn(SingletonComponent.class)
    interface MedWidgetEntryPoint {
        AppDao getAppDao();
    }

    // A widget has no screen to cancel the work from; goAsync() bounds it, so its handle is not kept.
    @SuppressLint("CheckResult")
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        // Read off the main thread; goAsync keeps the app alive until the widget is drawn.
        PendingResult pending = goAsync();
        Context app = context.getApplicationContext();
        EntryPointAccessors.fromApplication(app, MedWidgetEntryPoint.class).getAppDao()
                .getAllMedicationsSync()
                .map(meds -> NextDose.of(meds, LocalDateTime.now()))
                .subscribeOn(Schedulers.io())
                .doFinally(pending::finish)
                .subscribe(next -> {
                    for (int id : ids) manager.updateAppWidget(id, views(app, next));
                }, e -> AppLog.error("MedWidget", "Widget not updated", e));
    }

    /** The same "up next" as the Home card, including a missed dose. */
    private static RemoteViews views(Context context, NextDose.Result next) {
        RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_med);
        String name, time = "", dosage = "";
        switch (next.kind()) {
            case NEXT, OVERDUE -> {
                name = next.med().getName();
                String at = next.time().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
                time = next.kind() == NextDose.Kind.OVERDUE ? "Overdue · " + at : at;
                dosage = next.med().getDosage() != null ? next.med().getDosage() : "";
            }
            case ALL_DONE -> name = "All done for today ✅";
            case NONE_TODAY -> name = "No doses today";
            default -> name = "No medications yet";
        }
        rv.setTextViewText(R.id.tvWidgetMedName, name);
        rv.setTextViewText(R.id.tvWidgetMedTime, time);
        rv.setTextViewText(R.id.tvWidgetMedDosage, dosage);
        return rv;
    }

    public static void requestUpdate(Context context) {
        Intent intent = new Intent(context, MedWidgetProvider.class);
        intent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(
                new ComponentName(context, MedWidgetProvider.class));
        intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
        context.sendBroadcast(intent);
    }
}
