package com.vitalflow.app.utils;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import com.vitalflow.app.widget.CycleWidgetProvider;
import com.vitalflow.app.widget.MedWidgetProvider;
import com.vitalflow.app.widget.QuickWaterWidgetProvider;
import com.vitalflow.app.widget.TodayWidgetProvider;
import com.vitalflow.app.widget.WaterWidgetProvider;

/** Redraws every VitalFlow widget on the home screen (each reads its own data). */
public final class WidgetUpdateHelper {

    private static final Class<?>[] WIDGETS = {
            WaterWidgetProvider.class, QuickWaterWidgetProvider.class, MedWidgetProvider.class,
            CycleWidgetProvider.class, TodayWidgetProvider.class
    };

    private WidgetUpdateHelper() {
    }

    public static void updateWidgets(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (Class<?> widget : WIDGETS) {
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, widget));
            if (ids.length == 0) continue;
            Intent intent = new Intent(context, widget)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
            context.sendBroadcast(intent);
        }
    }
}
