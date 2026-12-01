package com.vitalflow.app.widget;

import java.time.format.FormatStyle;
import java.time.format.DateTimeFormatter;
import java.time.LocalTime;
import java.time.LocalDate;
import com.vitalflow.app.utils.MedSchedule;
import com.vitalflow.app.utils.DateKeys;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import com.vitalflow.app.R;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.Medication;

import java.util.List;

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

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        new Thread(() -> {
            try {
                MedWidgetEntryPoint ep = EntryPointAccessors.fromApplication(
                        context.getApplicationContext(), MedWidgetEntryPoint.class);
                AppDao dao = ep.getAppDao();
                List<Medication> meds = dao.getAllMedicationsSync().blockingGet();

                LocalDate today = LocalDate.now();
                LocalTime now = LocalTime.now().withSecond(0).withNano(0);

                // The earliest dose still to come today. (Dose times are stored as "08:00 AM"; this used to
                // look for words like "morning" and so always assumed 8 AM.)
                Medication next = null;
                LocalTime nextTime = null;
                for (Medication m : meds) {
                    if (!MedSchedule.isScheduledOn(m, today)) continue;
                    if ("TAKEN".equalsIgnoreCase(m.getStatus())) continue;
                    LocalTime dose = DateKeys.parseDoseTime(m.getTime());
                    if (dose == null || dose.isBefore(now)) continue;
                    if (nextTime == null || dose.isBefore(nextTime)) {
                        next = m;
                        nextTime = dose;
                    }
                }

                for (int id : ids) {
                    RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_med);
                    if (next != null) {
                        rv.setTextViewText(R.id.tvWidgetMedName, next.getName());
                        rv.setTextViewText(R.id.tvWidgetMedTime,
                                nextTime.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)));
                        rv.setTextViewText(R.id.tvWidgetMedDosage,
                                next.getDosage() != null ? next.getDosage() : "");
                    } else {
                        rv.setTextViewText(R.id.tvWidgetMedName, "All done for today ✅");
                        rv.setTextViewText(R.id.tvWidgetMedTime, "");
                        rv.setTextViewText(R.id.tvWidgetMedDosage, "");
                    }
                    manager.updateAppWidget(id, rv);
                }
            } catch (Exception ignored) {}
        }).start();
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
