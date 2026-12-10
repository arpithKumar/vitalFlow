package com.vitalflow.app.ui.meds;

import android.content.Context;

import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.data.repository.MedicationRepository;

import java.util.List;
import java.util.stream.Collectors;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Before a new medication is saved, asks Gemini whether it may interact with the ones already
 * saved. Only a possible interaction is shown; when none is found nothing is said, so a
 * combination is never presented as safe (docs/AI_SAFETY.md §4). Any failure lets the save go on.
 */
final class InteractionCheck {

    interface Host {
        /** False once the sheet's views are gone (closed or turned): then nothing more is shown. */
        boolean isShowing();

        Context context();

        void setChecking(boolean checking);

        /** Save the medication. */
        void proceed();
    }

    private InteractionCheck() {
    }

    static Disposable run(MedicationRepository medications, GeminiRepository gemini,
                          String name, String dosage, Host host) {
        host.setChecking(true);
        return medications.allOnce()
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(existing -> {
                    if (existing.isEmpty()) done(host, false, null);
                    else ask(gemini, existing, name, dosage, host);
                }, error -> done(host, false, null));
    }

    private static void ask(GeminiRepository gemini, List<Medication> existing, String name, String dosage, Host host) {
        List<String> names = existing.stream().map(Medication::getName).collect(Collectors.toList());
        gemini.checkInteraction(names, name, dosage, new GeminiRepository.InteractionCallback() {
            @Override
            public void onResult(boolean possibleInteraction, @Nullable String note) {
                done(host, possibleInteraction, note);
            }

            @Override
            public void onError(Throwable t) {
                done(host, false, null);
            }
        });
    }

    private static void done(Host host, boolean possibleInteraction, @Nullable String note) {
        if (!host.isShowing()) return;
        host.setChecking(false);
        if (!possibleInteraction) {
            host.proceed();
            return;
        }
        android.content.Context c = host.context();
        String advice = c.getString(R.string.interaction_advice);
        String message = note != null ? note + "\n\n" + advice : advice;
        new MaterialAlertDialogBuilder(c)
                .setTitle(R.string.interaction_title)
                .setMessage(message)
                .setIcon(R.drawable.ic_tb_alert_circle)
                .setPositiveButton(R.string.interaction_add_anyway, (dialog, which) -> host.proceed())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
