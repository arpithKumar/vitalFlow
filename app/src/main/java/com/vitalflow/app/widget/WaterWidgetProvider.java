package com.vitalflow.app.widget;

import com.vitalflow.app.data.people.Person;
import io.reactivex.rxjava3.core.Completable;
import com.vitalflow.app.utils.Goals;
import com.vitalflow.app.utils.DateKeys;
import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.MainActivity;
import com.vitalflow.app.R;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.PeriodLog;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import com.vitalflow.app.ui.period.CyclePrediction;

import dagger.hilt.android.EntryPointAccessors;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class WaterWidgetProvider extends AppWidgetProvider {

    private static final String TAG = "WaterWidget";

    // -----------------------------------------------------------------------
    // Hilt EntryPoint — AppWidgetProvider cannot use @AndroidEntryPoint;
    // use EntryPointAccessors instead (same pattern as MedWidgetProvider).
    // -----------------------------------------------------------------------
    private static AppDao getAppDao(Context context) {
        return EntryPointAccessors.fromApplication(
                context.getApplicationContext(), WidgetEntryPoint.class).getAppDao();
    }

    // -----------------------------------------------------------------------
    // Actions
    // -----------------------------------------------------------------------
    /** The goal when today has no row yet (as on Home). */
    private static final int DEFAULT_GOAL_ML = 2000;

    public static final String ACTION_ADD_WATER  = "com.vitalflow.app.ACTION_ADD_WATER";
    public static final String ACTION_RESET_WATER = "com.vitalflow.app.ACTION_RESET_WATER";
    public static final String ACTION_LOG_MOOD   = "com.vitalflow.app.ACTION_LOG_MOOD";
    public static final String EXTRA_MOOD_VALUE  = "extra_mood_value";

    // -----------------------------------------------------------------------
    // Lifecycle
    // -----------------------------------------------------------------------
    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    @SuppressLint("CheckResult")
    private void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        AppDao appDao = getAppDao(context);

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_water);
        Intent appIntent = new Intent(context, MainActivity.class);
        appIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent appPendingIntent = PendingIntent.getActivity(
                context, 0, appIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, appPendingIntent);

        setupActions(context, views);

        String today = DateKeys.today();
        Context app = context.getApplicationContext();
        Single.zip(
                        appDao.getDailyHealthSync(Person.YOU, today)
                                .defaultIfEmpty(new DailyHealth(today, 0, DEFAULT_GOAL_ML, 0, "0h", 0)),
                        appDao.getAllLogsSync(Person.YOU),
                        WidgetData::new
                )
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(data -> {
                    // Water against the day's own goal.
                    NumberFormat number = NumberFormat.getIntegerInstance();
                    int intake = data.health.getWaterIntakeMl();
                    int goal = data.health.getWaterGoalMl() > 0 ? data.health.getWaterGoalMl() : DEFAULT_GOAL_ML;
                    views.setTextViewText(R.id.tvWidgetIntake, app.getString(R.string.widget_ml, number.format(intake)));
                    views.setTextViewText(R.id.tvWidgetGoal, app.getString(R.string.widget_of_goal, number.format(goal)));
                    int target = Math.min(WidgetBar.MAX, intake * WidgetBar.MAX / goal);
                    int from = WidgetBar.lastDrawn(app, appWidgetId, target);
                    views.setProgressBar(R.id.progressWater, WidgetBar.MAX, from, false);
                    views.setTextViewText(R.id.tvTitle, app.getString(intake >= goal ? R.string.widget_goal_reached : R.string.widget_water));

                    // The next period, as the Cycle screen predicts it.
                    LocalDate next = CyclePrediction.glance(data.periods, LocalDate.now()).next();
                    if (next != null) {
                        views.setTextViewText(R.id.tvWidgetStatus, app.getString(R.string.widget_next_period,
                                next.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))));
                        views.setViewVisibility(R.id.tvWidgetStatus, View.VISIBLE);
                    } else {
                        views.setViewVisibility(R.id.tvWidgetStatus, View.GONE);
                    }

                    showMood(app, views, data.health.getMoodRating());

                    appWidgetManager.updateAppWidget(appWidgetId, views);
                    WidgetBar.fill(app, appWidgetManager, appWidgetId, from, target);
                }, e -> AppLog.error(TAG, "Widget not updated", e));
    }

    // -----------------------------------------------------------------------
    // Receive
    // -----------------------------------------------------------------------
    // A widget has no screen to cancel the work from; goAsync() bounds it, so its handle is not kept.
    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        WidgetBar.forget(context, appWidgetIds);
    }

    @SuppressLint("CheckResult")
    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent.getAction();
        AppDao appDao = getAppDao(context);
        String today = DateKeys.today();
        long now = System.currentTimeMillis();

        // One statement per tap, so quick taps and saves from the app all count.
        Completable write;
        String done, failure;
        if (ACTION_ADD_WATER.equals(action)) {
            write = appDao.addWater(Person.YOU, today, 250, Goals.water(context), now);
            done = context.getString(R.string.widget_water_added);
            failure = "Water not added from the widget";
        } else if (ACTION_RESET_WATER.equals(action)) {
            write = appDao.resetWater(Person.YOU, today, Goals.water(context), now);
            done = context.getString(R.string.widget_water_reset);
            failure = "Water not reset from the widget";
        } else if (ACTION_LOG_MOOD.equals(action)) {
            write = appDao.setMood(Person.YOU, today, intent.getIntExtra(EXTRA_MOOD_VALUE, 3), Goals.water(context), now);
            done = context.getString(R.string.widget_mood_saved);
            failure = "Mood not saved from the widget";
        } else {
            return;
        }
        // Keeps the app alive until the write is done (it used to be able to stop halfway).
        PendingResult pending = goAsync();
        write.subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .doFinally(pending::finish)
                .subscribe(() -> {
                    triggerUpdate(context);
                    Toast.makeText(context, done, Toast.LENGTH_SHORT).show();
                }, e -> AppLog.error(TAG, failure, e));
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------
    private static final int[] MOODS = {
            R.id.btnWidgetMood1, R.id.btnWidgetMood2, R.id.btnWidgetMood3, R.id.btnWidgetMood4, R.id.btnWidgetMood5};
    private static final int[] MOOD_NAMES = {
            R.string.home_mood_1, R.string.home_mood_2, R.string.home_mood_3, R.string.home_mood_4, R.string.home_mood_5};

    /** Marks today's mood (1–5; 0 = none yet) as on Home: its face on a disc in the water colour. */
    private static void showMood(Context c, RemoteViews views, int mood) {
        for (int i = 0; i < MOODS.length; i++) {
            boolean chosen = mood == i + 1;
            views.setInt(MOODS[i], "setBackgroundResource", chosen ? R.drawable.bg_widget_mood_chosen : 0);
            views.setInt(MOODS[i], "setColorFilter",
                    ContextCompat.getColor(c, chosen ? R.color.lumen_hue_blue : R.color.lumen_muted));
            String name = c.getString(MOOD_NAMES[i]);
            views.setContentDescription(MOODS[i], chosen ? c.getString(R.string.widget_mood_chosen, name) : name);
        }
    }

    private void setupActions(Context context, RemoteViews views) {
        views.setOnClickPendingIntent(R.id.btnWidgetAdd,  createPI(context, ACTION_ADD_WATER, 0));
        views.setOnClickPendingIntent(R.id.btnWidgetReset, createPI(context, ACTION_RESET_WATER, 99));
        views.setOnClickPendingIntent(R.id.btnWidgetMood1, createMoodPI(context, 1));
        views.setOnClickPendingIntent(R.id.btnWidgetMood2, createMoodPI(context, 2));
        views.setOnClickPendingIntent(R.id.btnWidgetMood3, createMoodPI(context, 3));
        views.setOnClickPendingIntent(R.id.btnWidgetMood4, createMoodPI(context, 4));
        views.setOnClickPendingIntent(R.id.btnWidgetMood5, createMoodPI(context, 5));
    }

    private PendingIntent createPI(Context context, String action, int reqCode) {
        Intent intent = new Intent(context, WaterWidgetProvider.class);
        intent.setAction(action);
        return PendingIntent.getBroadcast(context, reqCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private PendingIntent createMoodPI(Context context, int value) {
        Intent intent = new Intent(context, WaterWidgetProvider.class);
        intent.setAction(ACTION_LOG_MOOD);
        intent.putExtra(EXTRA_MOOD_VALUE, value);
        return PendingIntent.getBroadcast(context, value, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void triggerUpdate(Context context) {
        AppWidgetManager man = AppWidgetManager.getInstance(context);
        int[] ids = man.getAppWidgetIds(new ComponentName(context, WaterWidgetProvider.class));
        onUpdate(context, man, ids);
    }

    private static class WidgetData {
        final DailyHealth health;
        final List<PeriodLog> periods;

        WidgetData(DailyHealth health, List<PeriodLog> periods) {
            this.health = health;
            this.periods = periods;
        }
    }
}
