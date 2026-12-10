package com.vitalflow.app.widget;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.RemoteViews;

import com.vitalflow.app.R;

/**
 * The water widget's bar fills smoothly. Widgets can't animate, so the fill is a few quick partial
 * updates (ease-out, about half a second); with animations off it jumps straight to the new value.
 */
final class WidgetBar {

    private static final String PREFS = "widget_prefs";
    /** Fine steps, so the fill doesn't jump (the bar is 1,000 steps long). */
    static final int MAX = 1000;
    private static final int FRAMES = 24;
    private static final long FRAME_MS = 20;

    private WidgetBar() {
    }

    /** What the bar showed last time (the new value the first time). */
    static int lastDrawn(Context context, int widgetId, int fallback) {
        return prefs(context).getInt(key(widgetId), fallback);
    }

    static void fill(Context context, AppWidgetManager manager, int widgetId, int from, int to) {
        prefs(context).edit().putInt(key(widgetId), to).apply();
        if (from == to) return;
        if (!animationsOn(context)) {
            draw(context, manager, widgetId, to);
            return;
        }
        Handler handler = new Handler(Looper.getMainLooper());
        for (int i = 1; i <= FRAMES; i++) {
            float t = i / (float) FRAMES;
            float eased = 1 - (1 - t) * (1 - t) * (1 - t); // ease-out cubic
            int value = Math.round(from + (to - from) * eased);
            handler.postDelayed(() -> draw(context, manager, widgetId, value), i * FRAME_MS);
        }
    }

    /** A removed widget leaves nothing behind. */
    static void forget(Context context, int[] widgetIds) {
        SharedPreferences.Editor edit = prefs(context).edit();
        for (int id : widgetIds) edit.remove(key(id));
        edit.apply();
    }

    private static void draw(Context context, AppWidgetManager manager, int widgetId, int value) {
        RemoteViews bar = new RemoteViews(context.getPackageName(), R.layout.widget_water);
        bar.setProgressBar(R.id.progressWater, MAX, value, false);
        manager.partiallyUpdateAppWidget(widgetId, bar);
    }

    private static boolean animationsOn(Context context) {
        return Settings.Global.getFloat(context.getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String key(int widgetId) {
        return "water_bar_fine_" + widgetId;
    }
}
