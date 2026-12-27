package com.vitalflow.app.reminders;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.vitalflow.app.R;
import com.vitalflow.app.data.account.FocusAreas;
import com.vitalflow.app.data.account.FocusChoice;
import com.vitalflow.app.data.fitness.FitnessDao;
import com.vitalflow.app.data.fitness.FitnessSettings;
import com.vitalflow.app.data.fitness.Rotation;
import com.vitalflow.app.data.fitness.Routine;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.data.fitness.WorkoutReminderRule;
import com.vitalflow.app.data.people.Person;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.NotificationChannels;
import com.vitalflow.app.utils.NotificationHelper;
import com.vitalflow.app.widget.WidgetEntryPoint;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.TimeUnit;

import dagger.hilt.android.EntryPointAccessors;

/**
 * The optional workout reminder (Fitness settings; off by default): one daily check at the chosen
 * time that reminds you on the chosen days, unless you already trained that day. Yours only.
 */
public final class WorkoutReminders {

    private static final String WORK = "workout_reminder";
    static final int NOTIF_ID = 4601;

    private WorkoutReminders() {
    }

    /** On start and after a settings change ({@code changed}: set again from now). */
    public static void schedule(Context c, boolean changed) {
        FitnessSettings s = FitnessSettings.of(c);
        WorkManager wm = WorkManager.getInstance(c);
        if (!s.reminderOn()) {
            wm.cancelUniqueWork(WORK);
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        int minutes = s.reminderTime();
        LocalDateTime next = now.toLocalDate().atTime(minutes / 60, minutes % 60);
        if (!next.isAfter(now)) next = next.plusDays(1);
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(Check.class, 1, TimeUnit.DAYS)
                .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
                .build();
        wm.enqueueUniquePeriodicWork(WORK,
                changed ? ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE : ExistingPeriodicWorkPolicy.KEEP, request);
    }

    public static void ensureScheduled(Context c) {
        schedule(c, false);
    }

    /** The daily check. */
    public static class Check extends Worker {

        public Check(@NonNull Context context, @NonNull WorkerParameters params) {
            super(context, params);
        }

        @NonNull
        @Override
        public Result doWork() {
            Context c = getApplicationContext();
            try {
                FitnessSettings s = FitnessSettings.of(c);
                FocusChoice focus = FocusAreas.read(c);
                if (!s.reminderOn() || !focus.has(FocusChoice.FITNESS)) return Result.success();
                FitnessDao dao = EntryPointAccessors.fromApplication(c, WidgetEntryPoint.class).getFitnessDao();
                List<Workout> mine = dao.getWorkoutsSync(Person.YOU).blockingGet();
                if (!WorkoutReminderRule.due(s.reminderDays(), LocalDate.now(), mine, ZoneId.systemDefault())) {
                    return Result.success();
                }
                List<Routine> routines = dao.getRoutinesSync(Person.YOU).blockingGet();
                Routine next = Rotation.next(routines, mine);
                String text = next != null ? c.getString(R.string.notif_workout_reminder_next, next.name)
                        : c.getString(R.string.notif_workout_reminder_plain);
                NotificationHelper.post(c, NOTIF_ID, NotificationHelper.privateLumen(c, NotificationChannels.WORKOUT_REMINDERS.id,
                                R.color.lumen_hue_green)
                        .setContentTitle(c.getString(R.string.notif_workout_reminder_title))
                        .setContentText(text)
                        .setAutoCancel(true)
                        .setContentIntent(NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_FITNESS, NOTIF_ID)));
            } catch (RuntimeException e) {
                AppLog.error("WorkoutReminders", "Workout reminder not checked", e);
            }
            return Result.success();
        }
    }
}
