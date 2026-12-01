package com.vitalflow.app.utils;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.Medication;

import java.util.Calendar;
import java.util.Date;
import java.util.List;

import dagger.hilt.EntryPoint;
import dagger.hilt.InstallIn;
import dagger.hilt.android.EntryPointAccessors;
import dagger.hilt.components.SingletonComponent;

public class MedicationWorker extends Worker {

    @EntryPoint
    @InstallIn(SingletonComponent.class)
    interface WorkerEntryPoint {
        AppDao getAppDao();
    }

    public MedicationWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();

        // 1. Manual Hilt Injection
        WorkerEntryPoint hiltEntryPoint = EntryPointAccessors.fromApplication(context, WorkerEntryPoint.class);
        AppDao appDao = hiltEntryPoint.getAppDao();

        // 2. Fetch Data (RxJava Fix)
        List<Medication> meds;
        try {
            meds = appDao.getAllMedicationsSync().blockingGet();
        } catch (Exception e) {
            Log.e("MedWorker", "Failed to fetch meds", e);
            return Result.failure();
        }

        if (meds == null || meds.isEmpty()) return Result.success();

        // 3. Check Logic
        checkMedications(context, meds);

        return Result.success();
    }

    private void checkMedications(Context context, List<Medication> meds) {
        java.time.LocalDate todayDate = java.time.LocalDate.now();
        String today = DateKeys.day(todayDate);
        long nowMillis = System.currentTimeMillis();

        for (Medication m : meds) {
            // A. Due today: within its start and end dates, and on one of its days
            if (!MedSchedule.isScheduledOn(m, todayDate)) continue;

            // B. Check if already completed today
            int taken = 0;
            if (m.getLastActionDate() != null && m.getLastActionDate().equals(today)) {
                taken = m.getTimesTakenToday();
                if (taken >= m.getFrequencyPerDay()) continue;
            }

            // C. Calculate Time
            try {
                java.time.LocalTime startTime = DateKeys.parseDoseTime(m.getTime());

                if (startTime != null) {
                    Calendar target = Calendar.getInstance();
                    target.setTimeInMillis(nowMillis); // Base on current day

                    target.set(Calendar.HOUR_OF_DAY, startTime.getHour());
                    target.set(Calendar.MINUTE, startTime.getMinute());
                    target.set(Calendar.SECOND, 0);

                    int intervalHours = 12 / Math.max(1, m.getFrequencyPerDay());
                    target.add(Calendar.HOUR_OF_DAY, taken * intervalHours);

                    long diff = target.getTimeInMillis() - nowMillis;
                    long diffMinutes = diff / (1000 * 60);

                    if (diffMinutes >= -5 && diffMinutes <= 20) {
                        String doseDisplayTime = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
                                .format(target.getTime());
                        NotificationHelper.sendMedicationReminder(context, m, doseDisplayTime);
                    }
                }
            } catch (Exception e) {
                Log.e("MedWorker", "Date parsing error", e);
            }

            // Low stock proactive alert (≤ 7 pills left)
            if (m.getPillsLeft() > 0 && m.getPillsLeft() <= 7) {
                NotificationHelper.sendLowStockAlert(context, m.getName(), m.getPillsLeft());
            }
        }
    }
}