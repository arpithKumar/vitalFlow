package com.vitalflow.app.workers;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.vitalflow.app.BuildConfig;

import androidx.annotation.NonNull;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.utils.HealthConnectManager;
import com.vitalflow.app.utils.HealthConnectVitals;

import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import dagger.hilt.EntryPoint;
import dagger.hilt.InstallIn;
import dagger.hilt.android.EntryPointAccessors;
import dagger.hilt.components.SingletonComponent;
import kotlin.Unit;

public class HealthSyncWorker extends Worker {

    /** Account setting (erased on log out): Health Connect changes up to this time are imported. */
    private static final String KEY_VITALS_CHANGED_AFTER = "hc_vitals_changed_after";

    public HealthSyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        if (BuildConfig.DEBUG) Log.d("HealthSyncWorker", "Starting health sync...");

        HealthWorkerEntryPoint entryPoint = EntryPointAccessors.fromApplication(
                getApplicationContext(),
                HealthWorkerEntryPoint.class
        );
        AppDao appDao = entryPoint.getAppDao();

        HealthConnectManager hcManager = new HealthConnectManager(getApplicationContext());
        if (!hcManager.isAvailable()) return Result.success();

        String todayDateKey = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                .format(new Date());
        DailyHealth dailyHealth;

        try {
            dailyHealth = appDao.getDailyHealthSync(todayDateKey)
                    .blockingGet();
        } catch (Exception e) {
            Log.e("HealthSyncWorker", "Error fetching daily health data", e);
            dailyHealth = null;
        }

        if (dailyHealth == null) {
            dailyHealth = new DailyHealth(todayDateKey, 0, 2000, 0, "0h 0m", 0);
        }

        CountDownLatch latch = new CountDownLatch(3);
        final DailyHealth finalHealth = dailyHealth;

        hcManager.readTodaySteps(steps -> {
            if (steps > finalHealth.getStepCount()) {
                finalHealth.setStepCount(steps.intValue());
            }
            latch.countDown();
            return Unit.INSTANCE;
        });

        hcManager.readSleepAndCalories((calories, sleep) -> {
            if (!sleep.equals("0h 0m")) {
                finalHealth.setSleepDuration(sleep);
            }
            latch.countDown();
            return Unit.INSTANCE;
        });

        // Results arrive on the main thread; the database is written below, on this worker's thread.
        AtomicLong avgBpm = new AtomicLong();
        hcManager.readAvgHeartRate(bpm -> {
            avgBpm.set(bpm);
            latch.countDown();
            return Unit.INSTANCE;
        });

        try {
            latch.await(15, TimeUnit.SECONDS);
            appDao.insertDailyHealth(finalHealth).blockingAwait();
            if (avgBpm.get() > 0) {
                // One entry per day, replaced as the average changes.
                appDao.insertVital(new HealthConnectVitals(ZoneId.systemDefault())
                        .dailyHeartRate(LocalDate.now(), avgBpm.get(), Instant.now())).blockingAwait();
            }
            importVitals(hcManager, appDao);
            if (BuildConfig.DEBUG) Log.d("HealthSyncWorker", "Health sync completed successfully");
            return Result.success();
        } catch (Exception e) {
            Log.e("HealthSyncWorker", "Error syncing health data", e);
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

    @EntryPoint
    @InstallIn(SingletonComponent.class)
    public interface HealthWorkerEntryPoint {
        AppDao getAppDao();
    }
}
