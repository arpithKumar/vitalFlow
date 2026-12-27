package com.vitalflow.app.workers;

import android.content.Context;
import android.content.SharedPreferences;


import androidx.annotation.NonNull;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.vitalflow.app.utils.Goals;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.utils.HealthConnectManager;
import com.vitalflow.app.utils.HealthConnectVitals;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.data.account.FocusAreas;
import com.vitalflow.app.data.account.FocusChoice;
import com.vitalflow.app.data.fitness.FitnessDao;
import com.vitalflow.app.data.fitness.FitnessSettings;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.widget.WidgetEntryPoint;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import dagger.hilt.EntryPoint;
import dagger.hilt.InstallIn;
import dagger.hilt.android.EntryPointAccessors;
import dagger.hilt.components.SingletonComponent;
import kotlin.Unit;

/**
 * Imports steps, sleep, the day's average heart rate and new device readings (blood pressure,
 * SpO2, weight) from Health Connect, now and every 4 hours.
 */
public class HealthSyncWorker extends Worker {

    private static final String TAG = "HealthSyncWorker";

    /** Account setting (erased on log out): Health Connect changes up to this time are imported. */
    private static final String KEY_VITALS_CHANGED_AFTER = "hc_vitals_changed_after";
    private static final String KEY_WORKOUTS_CHANGED_AFTER = "hc_workouts_changed_after";

    public HealthSyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        AppDao appDao = EntryPointAccessors.fromApplication(getApplicationContext(), HealthWorkerEntryPoint.class)
                .getAppDao();
        HealthConnectManager hcManager = new HealthConnectManager(getApplicationContext());
        if (!hcManager.isAvailable()) return Result.success();

        // Read everything first. Results arrive on the main thread; nothing is written until all
        // are in (or 15 seconds passed), and then only the columns Health Connect owns.
        CountDownLatch latch = new CountDownLatch(3);
        AtomicReference<Long> steps = new AtomicReference<>();
        AtomicReference<String> sleep = new AtomicReference<>();
        AtomicLong avgBpm = new AtomicLong();
        hcManager.readTodaySteps(count -> {
            steps.set(count);
            latch.countDown();
            return Unit.INSTANCE;
        });
        hcManager.readSleep(duration -> {
            sleep.set(duration);
            latch.countDown();
            return Unit.INSTANCE;
        });
        hcManager.readAvgHeartRate(bpm -> {
            avgBpm.set(bpm);
            latch.countDown();
            return Unit.INSTANCE;
        });

        try {
            if (!latch.await(15, TimeUnit.SECONDS)) AppLog.warn(TAG, "Health Connect answered only partly; saving what arrived");
            // Steps and sleep only: water, mood or goals saved meanwhile are kept.
            appDao.applyHealthConnect(DateKeys.today(), steps.get(), sleep.get(),
                            Goals.water(getApplicationContext()), System.currentTimeMillis())
                    .blockingAwait();
            if (avgBpm.get() > 0) {
                // One entry per day, replaced as the average changes.
                appDao.insertVital(new HealthConnectVitals(ZoneId.systemDefault())
                        .dailyHeartRate(LocalDate.now(), avgBpm.get(), Instant.now())).blockingAwait();
            }
            importVitals(hcManager, appDao);
            importWorkouts(hcManager);
            return Result.success();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.retry();
        } catch (Exception e) {
            // A database or Health Connect failure: try again later.
            AppLog.error(TAG, "Health data not synced", e);
            return Result.retry();
        }
    }

    /** Reads Health Connect now and every 4 hours after that. */
    public static void schedule(Context context) {
        WorkManager workManager = WorkManager.getInstance(context);
        workManager.enqueueUniqueWork("HealthConnectNow", ExistingWorkPolicy.KEEP,
                new OneTimeWorkRequest.Builder(HealthSyncWorker.class).build());
        workManager.enqueueUniquePeriodicWork("HealthConnectAutoSync", ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(HealthSyncWorker.class, 4, TimeUnit.HOURS).build());
    }

    /**
     * Adds blood pressure, SpO2 and weight readings that are new or changed in Health Connect since
     * the last import. A reading the user deleted here is not brought back unless it changes there.
     */
    private void importVitals(HealthConnectManager hcManager, AppDao appDao) throws Exception {
        if (!hcManager.hasHealthConnect()) return;
        SharedPreferences prefs = getApplicationContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        Instant startedAt = Instant.now();
        Instant changedAfter = Instant.ofEpochMilli(prefs.getLong(KEY_VITALS_CHANGED_AFTER, 0));
        for (Vital vital : hcManager.readNewVitalsBlocking(changedAfter)) {
            appDao.insertVital(vital).blockingAwait();
        }
        prefs.edit().putLong(KEY_VITALS_CHANGED_AFTER, startedAt.toEpochMilli()).apply();
    }

    /**
     * Runs, rides and other sessions from Health Connect, as your workouts (read-only), while Fitness
     * is one of your areas and "Workouts from Health Connect" is on. Count toward the weekly goal.
     */
    private void importWorkouts(HealthConnectManager hcManager) throws Exception {
        Context c = getApplicationContext();
        if (!hcManager.hasHealthConnect() || !FitnessSettings.of(c).healthConnectWorkouts()
                || !FocusAreas.read(c).has(FocusChoice.FITNESS)) return;
        SharedPreferences prefs = c.getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        Instant startedAt = Instant.now();
        Instant changedAfter = Instant.ofEpochMilli(prefs.getLong(KEY_WORKOUTS_CHANGED_AFTER, 0));
        FitnessDao dao = EntryPointAccessors.fromApplication(c, WidgetEntryPoint.class).getFitnessDao();
        for (Workout w : hcManager.readNewWorkoutsBlocking(changedAfter)) dao.saveWorkout(w).blockingAwait();
        prefs.edit().putLong(KEY_WORKOUTS_CHANGED_AFTER, startedAt.toEpochMilli()).apply();
    }

    @EntryPoint
    @InstallIn(SingletonComponent.class)
    public interface HealthWorkerEntryPoint {
        AppDao getAppDao();
    }
}
