package com.vitalflow.app.widget;

import com.vitalflow.app.data.people.Person;
import android.annotation.SuppressLint;
import java.time.LocalDateTime;
import io.reactivex.rxjava3.schedulers.Schedulers;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.ui.home.NextDose;
import java.time.format.FormatStyle;
import java.time.format.DateTimeFormatter;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.widget.RemoteViews;
import com.vitalflow.app.utils.NotificationHelper;
import androidx.core.content.ContextCompat;

import com.vitalflow.app.R;


import dagger.hilt.android.EntryPointAccessors;

public class MedWidgetProvider extends AppWidgetProvider {

    private static final int MED_WIDGET_REQUEST = 4301;

    // A widget has no screen to cancel the work from; goAsync() bounds it, so its handle is not kept.
    @SuppressLint("CheckResult")
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        // Read off the main thread; goAsync keeps the app alive until the widget is drawn.
        PendingResult pending = goAsync();
        Context app = context.getApplicationContext();
        EntryPointAccessors.fromApplication(app, WidgetEntryPoint.class).getAppDao()
                .getMedicationsSync(Person.YOU)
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
        // Tapping the widget opens Meds.
        rv.setOnClickPendingIntent(R.id.widgetMedRoot,
                NotificationHelper.getDeepLinkIntent(context, NotificationHelper.DEST_MEDS, MED_WIDGET_REQUEST));
        String name, line = "";
        boolean overdue = false;
        // Medicines turned off in Settings › Focus areas: say so; a tap opens Focus areas.
        if (!com.vitalflow.app.data.account.FocusAreas.read(context).has(com.vitalflow.app.data.account.FocusChoice.MEDICINES)) {
            rv.setOnClickPendingIntent(R.id.widgetMedRoot,
                    NotificationHelper.getDeepLinkIntent(context, NotificationHelper.DEST_FOCUS, MED_WIDGET_REQUEST));
            rv.setTextViewText(R.id.tvWidgetMedName, context.getString(R.string.widget_meds_off_title));
            rv.setTextViewText(R.id.tvWidgetMedTime, context.getString(R.string.widget_area_off_body));
            rv.setViewVisibility(R.id.tvWidgetMedTime, android.view.View.VISIBLE);
            rv.setTextColor(R.id.tvWidgetMedTime, ContextCompat.getColor(context, R.color.lumen_muted));
            return rv;
        }
        switch (next.kind()) {
            case NEXT, OVERDUE -> {
                name = next.med().getName();
                String at = next.time().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
                overdue = next.kind() == NextDose.Kind.OVERDUE;
                if (overdue) at = context.getString(R.string.widget_overdue, at);
                String dosage = next.med().getDosage() != null ? next.med().getDosage().trim() : "";
                line = dosage.isEmpty() ? at : context.getString(R.string.widget_time_dose, at, dosage);
            }
            case ALL_DONE -> name = context.getString(R.string.widget_all_done);
            case NONE_TODAY -> name = context.getString(R.string.widget_none_today);
            default -> name = context.getString(R.string.widget_no_meds);
        }
        rv.setTextViewText(R.id.tvWidgetMedName, name);
        rv.setTextViewText(R.id.tvWidgetMedTime, line);
        rv.setViewVisibility(R.id.tvWidgetMedTime, line.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        rv.setTextColor(R.id.tvWidgetMedTime, ContextCompat.getColor(context, overdue ? R.color.lumen_signal_text : R.color.lumen_muted));
        return rv;
    }
}
