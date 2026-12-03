package com.vitalflow.app.reminders;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import androidx.annotation.WorkerThread;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.utils.DoseSchedule;
import com.vitalflow.app.utils.MedSchedule;

import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

/**
 * Sets one alarm per medication dose, for the next time that dose is due. When an alarm rings,
 * {@link MedReminderReceiver} shows the reminder and sets that dose's next alarm.
 *
 * <p>Alarms are exact when the user allows it (Android 12+: "Alarms &amp; reminders"); otherwise
 * Android may deliver them up to an hour late (it chooses the delivery window). Everything is re-scheduled whenever medications change,
 * at app start, after a reboot, and when the time, time zone or that permission changes.
 */
@Singleton
public class MedReminderScheduler {

    private static final String TAG = "MedReminders";
    static final String ACTION_DOSE_DUE = "com.vitalflow.app.action.DOSE_DUE";
    static final String EXTRA_MED_ID = "med_id";
    static final String EXTRA_DOSE_INDEX = "dose_index";
    /** Phone setting: the alarms currently set ("medId#index"), so removed doses can be cancelled. */
    private static final String PREFS = "reminder_prefs";
    private static final String KEY_SCHEDULED = "scheduled";

    private final Context context;
    private final AppDao dao;

    @Inject
    public MedReminderScheduler(@ApplicationContext Context context, AppDao dao) {
        this.context = context;
        this.dao = dao;
    }

    /** Whether alarms ring at the exact minute. Always true before Android 12. */
    public static boolean canRingOnTime(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true;
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        return alarms != null && alarms.canScheduleExactAlarms();
    }

    /** Cancels every reminder alarm and sets them again from the medications as they are now. */
    @WorkerThread
    public synchronized void rescheduleAll() {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        for (String key : prefs.getStringSet(KEY_SCHEDULED, new HashSet<>())) {
            int split = key.lastIndexOf('#');
            if (split > 0) cancel(key.substring(0, split), Integer.parseInt(key.substring(split + 1)));
        }

        Set<String> scheduled = new HashSet<>();
        ZonedDateTime now = ZonedDateTime.now();
        for (Medication med : dao.getAllMedicationsSync().blockingGet()) {
            List<Integer> doses = dosesOf(med);
            for (int i = 0; i < doses.size(); i++) {
                if (schedule(med, i, doses.get(i), now)) scheduled.add(med.getId() + "#" + i);
            }
        }
        prefs.edit().putStringSet(KEY_SCHEDULED, scheduled).apply();
        if (com.vitalflow.app.BuildConfig.DEBUG) Log.d(TAG, "Reminder alarms set: " + scheduled.size());
    }

    /** Sets the next alarm for one dose after it has rung. */
    @WorkerThread
    public void scheduleNext(Medication med, int doseIndex) {
        List<Integer> doses = dosesOf(med);
        if (doseIndex < doses.size()) schedule(med, doseIndex, doses.get(doseIndex), ZonedDateTime.now());
    }

    static List<Integer> dosesOf(Medication med) {
        return DoseSchedule.forMedication(med.getDoseTimes(), med.getTime(), med.getFrequencyPerDay());
    }

    private boolean schedule(Medication med, int index, int doseMinutes, ZonedDateTime now) {
        ZonedDateTime at = ReminderPlan.nextTrigger(doseMinutes, now, day -> MedSchedule.isScheduledOn(med, day));
        if (at == null) return false;
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (alarms == null) return false;
        long when = at.toInstant().toEpochMilli();
        PendingIntent pending = pendingIntent(med.getId(), index);
        if (canRingOnTime(context)) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending);
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending);
        }
        return true;
    }

    private void cancel(String medId, int index) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (alarms != null) alarms.cancel(pendingIntent(medId, index));
    }

    private PendingIntent pendingIntent(String medId, int index) {
        Intent intent = new Intent(context, MedReminderReceiver.class)
                .setAction(ACTION_DOSE_DUE)
                .putExtra(EXTRA_MED_ID, medId)
                .putExtra(EXTRA_DOSE_INDEX, index);
        return PendingIntent.getBroadcast(context, ReminderPlan.requestCode(medId, index), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
