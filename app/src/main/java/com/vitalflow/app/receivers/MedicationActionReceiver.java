package com.vitalflow.app.receivers;

import com.vitalflow.app.R;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import androidx.core.app.NotificationManagerCompat;

import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.data.repository.MedicationRepository;
import com.vitalflow.app.utils.NotificationHelper;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

@AndroidEntryPoint
public class MedicationActionReceiver extends BroadcastReceiver {

    @Inject
    MedicationRepository medications;

    private final CompositeDisposable disposables = new CompositeDisposable();

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        String medId = intent.getStringExtra("med_id");
        int notifId = intent.getIntExtra("notif_id", 0);

        // 1. Dismiss the notification immediately so the user knows the tap worked
        NotificationManagerCompat.from(context).cancel(notifId);

        // 2. Handle the action based on the intent's action
        if ("ACTION_MARK_TAKEN".equals(action) && medId != null) {
            // Update Database in Background. goAsync() keeps the process alive past
            // onReceive() returning — without it, the OS is free to kill the process
            // before the IO-thread write completes, silently dropping the "taken" mark.
            final PendingResult pendingResult = goAsync();
            disposables.add(
                medications.markTaken(medId) // one dose, skipped when today's doses are all taken
                    .subscribeOn(Schedulers.io())
                    // finish() only after the writes actually complete — not just dispatched —
                    // so the process isn't killed mid-write.
                    .subscribe(pendingResult::finish, throwable -> {
                        AppLog.error("MedicationAction", "Dose not marked taken", throwable);
                        pendingResult.finish();
                    })
            );
            Toast.makeText(context, R.string.notif_toast_taken, Toast.LENGTH_SHORT).show();

        } else if ("ACTION_SNOOZE".equals(action) && medId != null) {
            String medName = intent.getStringExtra("med_name");
            NotificationHelper.scheduleSnooze(context, medId, medName, intent.getStringExtra("person_name"));
            Toast.makeText(context, R.string.notif_toast_snoozed, Toast.LENGTH_SHORT).show();
        }
    }
}
