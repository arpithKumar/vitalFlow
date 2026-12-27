package com.vitalflow.app.workers;

import android.content.Context;

import androidx.annotation.NonNull;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.utils.NotificationHelper;

public class SnoozeWorker extends Worker {

    public SnoozeWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        String medId = getInputData().getString("med_id");
        String medName = getInputData().getString("med_name");

        if (medId != null && medName != null) {
            // Only the id and name are needed to remind again (Taken and Snooze work from the id).
            Medication snoozeMed = new Medication();
            snoozeMed.setId(medId);
            snoozeMed.setName(medName);
            snoozeMed.setDosage("");
            String now = LocalTime.now().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
            NotificationHelper.sendMedicationReminder(getApplicationContext(), snoozeMed, now,
                    getInputData().getString("person_name"));
        }

        return Result.success();
    }
}
