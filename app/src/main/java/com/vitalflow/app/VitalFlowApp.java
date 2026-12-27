package com.vitalflow.app;

import java.util.Set;
import com.vitalflow.app.ui.theme.ThemeMode;
import com.vitalflow.app.diagnostics.FirebaseCrashBackend;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.NotificationHelper;
import com.vitalflow.app.reminders.MedReminderScheduler;
import com.vitalflow.app.data.AppDatabase;
import androidx.work.WorkManager;
import androidx.room.InvalidationTracker;

import com.vitalflow.app.ui.safety.MedicalIdNotification;

import com.vitalflow.app.utils.WidgetUpdateHelper;
import androidx.annotation.NonNull;
import android.annotation.SuppressLint;
import android.app.Application;


import com.vitalflow.app.data.repair.StoredDateRepairJob;
import com.vitalflow.app.ai.safety.AiRemoteConfig;
import com.vitalflow.app.backup.BackupScheduler;
import com.vitalflow.app.reminders.HealthReminders;
import com.vitalflow.app.reminders.ReportReminderWorker;
import com.vitalflow.app.diagnostics.CrashReporting;

import javax.inject.Inject;

import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.schedulers.Schedulers;

import dagger.hilt.android.HiltAndroidApp;

@HiltAndroidApp
public class VitalFlowApp extends Application {

    @Inject
    com.vitalflow.app.data.account.FocusAreas focusAreas;
    @Inject
    CrashReporting crashReporting;

    @Inject
    StoredDateRepairJob dateRepair;

    @Inject
    MedReminderScheduler reminders;

    @Inject
    AppDatabase database;

    @Inject
    AiRemoteConfig aiRemoteConfig;

    // The start-up date repair is fire and forget for the life of the process; nothing ever cancels it.
    @SuppressLint("CheckResult")
    @Override
    public void onCreate() {
        super.onCreate();
        // Match the crash-reporting service to the user's saved opt-in (off by default).
        crashReporting.applySavedChoice();
        // Handled errors are reported too, only while the user is opted in (see AppLog).
        AppLog.install(cleaned -> {
            if (crashReporting.isEnabled()) FirebaseCrashBackend.recordHandled(cleaned);
        });

        // The remote AI off switch and emergency numbers (docs/AI_SAFETY.md §6).
        aiRemoteConfig.refresh();

        // Notification categories exist before any reminder, worker or receiver posts one, even
        // when the app has not been opened since an update added a category.
        NotificationHelper.createNotificationChannel(this);

        // Automatic backups at the time chosen in Settings (moves older schedules over).
        BackupScheduler.ensureScheduled(this);
        ReportReminderWorker.ensureScheduled(this);
        HealthReminders.ensureScheduled(this);
        com.vitalflow.app.reminders.WorkoutReminders.ensureScheduled(this);

        // The lock-screen Medical ID, when turned on (it isn't kept over an app update or a crash).
        MedicalIdNotification.refresh(this);

        // Light, dark or the phone's setting, applied before any screen opens (no flash).
        ThemeMode.applySaved(this);

        // Bluetooth pairing was removed; forget the last paired device older versions saved.
        deleteSharedPreferences("ble_prefs");

        // Dates saved by older versions in the phone's language are rewritten in the fixed format.
        // Fire and forget: it runs once per start, and screens cope with an unrepaired value meanwhile.
        // Then set every medication reminder (dose times are filled in by the repair).
        Completable.fromAction(dateRepair::run)
                .andThen(Completable.fromAction(reminders::rescheduleAll))
                .subscribeOn(Schedulers.io())
                .subscribe(() -> { }, e -> AppLog.error("VitalFlowApp", "Start-up repair or reminders failed", e));

        // Reminders follow every change to medications: added, edited, taken, restarted, deleted, restored.
        database.getInvalidationTracker().addObserver(new InvalidationTracker.Observer("medications") {
            @Override
            public void onInvalidated(@NonNull Set<String> tables) {
                Completable.fromAction(reminders::rescheduleAll)
                        .subscribeOn(Schedulers.io())
                        .subscribe(() -> { }, e -> AppLog.error("VitalFlowApp", "Reminders not updated", e));
                // The lock-screen Medical ID lists current medicines.
                MedicalIdNotification.refresh(VitalFlowApp.this);
            }
        });

        // Widgets follow every change to what they show, from the app, sync, imports or notifications.
        database.getInvalidationTracker().addObserver(
                new InvalidationTracker.Observer("medications", "period_logs", "daily_health") {
                    @Override
                    public void onInvalidated(@NonNull Set<String> tables) {
                        WidgetUpdateHelper.updateWidgets(VitalFlowApp.this);
                    }
                });

        // Widgets also follow focus areas (an area turned off says so on its widget).
        focusAreas.choice().observeForever(choice -> WidgetUpdateHelper.updateWidgets(VitalFlowApp.this));

        // Reminders used to come from a check every 15 minutes; alarms replace it.
        WorkManager.getInstance(this).cancelUniqueWork("MedicationCheck");
    }
}
