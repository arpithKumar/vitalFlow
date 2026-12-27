package com.vitalflow.app.reminders;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.DoseSchedule;
import com.vitalflow.app.utils.MedSchedule;
import com.vitalflow.app.utils.NotificationHelper;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** A dose's alarm rang: remind the user unless that dose is already taken or skipped, then set the next one. */
@AndroidEntryPoint
public class MedReminderReceiver extends BroadcastReceiver {

    private static final String TAG = "MedReminders";
    private static final int LOW_STOCK = 7;

    @Inject
    AppDao dao;

    @Inject
    MedReminderScheduler scheduler;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!MedReminderScheduler.ACTION_DOSE_DUE.equals(intent.getAction())) return;
        String medId = intent.getStringExtra(MedReminderScheduler.EXTRA_MED_ID);
        int index = intent.getIntExtra(MedReminderScheduler.EXTRA_DOSE_INDEX, -1);
        if (medId == null || index < 0) return;

        PendingResult result = goAsync(); // the database is read off the main thread
        Schedulers.io().scheduleDirect(() -> {
            try {
                Medication med = dao.getMedicationById(medId).blockingGet();
                remindIfDue(context, med, index, dao.personNameNow(med.getPersonId()));
                scheduler.scheduleNext(med, index);
            } catch (Exception e) {
                // A medication deleted since the alarm was set has nothing to remind about.
                AppLog.warn(TAG, "No reminder for " + medId, e);
            } finally {
                result.finish();
            }
        });
    }

    private static void remindIfDue(Context context, Medication med, int index, @androidx.annotation.Nullable String person) {
        // Medicines turned off in Settings › Focus areas: no reminders for your own (family's still ring).
        if (!FocusReminders.doseRemindersOn(com.vitalflow.app.data.account.FocusAreas.read(context), med.getPersonId())) return;
        LocalDate today = LocalDate.now();
        if (!MedSchedule.isScheduledOn(med, today)) return;
        boolean actedToday = DateKeys.day(today).equals(med.getLastActionDate());
        int taken = actedToday ? med.getTimesTakenToday() : 0;
        if (taken > index) return; // this dose (and every one before it) is already taken
        if (actedToday && "SKIPPED".equals(med.getDbStatus())) return;

        List<Integer> doses = MedReminderScheduler.dosesOf(med);
        if (index >= doses.size()) return;
        String at = DoseSchedule.time(doses.get(index)).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
        NotificationHelper.sendMedicationReminder(context, med, at, person);
        if (med.getPillsLeft() > 0 && med.getPillsLeft() <= LOW_STOCK) {
            NotificationHelper.sendLowStockAlert(context, NotificationHelper.forPerson(context, person, med.getName()), med.getPillsLeft());
        }
    }
}
