package com.vitalflow.app.widget;

import java.time.format.FormatStyle;
import java.time.format.DateTimeFormatter;
import java.time.LocalTime;
import java.time.LocalDate;
import com.vitalflow.app.utils.MedSchedule;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.DoseSchedule;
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

                // The earliest dose still to come today: each medication's next dose not taken yet.
                String todayKey = DateKeys.day(today);
                Medication next = null;
                LocalTime nextTime = null;
                for (Medication m : meds) {
                    if (!MedSchedule.isScheduledOn(m, today)) continue;
                    if ("TAKEN".equalsIgnoreCase(m.getStatus())) continue;
                    int taken = todayKey.equals(m.getLastActionDate()) ? m.getTimesTakenToday() : 0;
                    Integer minutes = DoseSchedule.nextDose(
                            DoseSchedule.forMedication(m.getDoseTimes(), m.getTime(), m.getFrequencyPerDay()), taken);
                    if (minutes == null) continue;
                    LocalTime dose = DoseSchedule.time(minutes);
                    if (dose.isBefore(now)) continue;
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
