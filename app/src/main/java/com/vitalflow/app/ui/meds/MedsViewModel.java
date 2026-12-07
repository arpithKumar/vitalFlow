package com.vitalflow.app.ui.meds;


import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.repository.DoseTaking;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.data.repository.MedicationRepository;

import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

@HiltViewModel
public class MedsViewModel extends ViewModel {

    private static final String TAG = "MedsViewModel";

    private final MedicationRepository medications;
    private final GeminiRepository geminiRepository;
    private final CompositeDisposable disposables = new CompositeDisposable();

    private final LiveData<List<Medication>> allMedications;

    @Inject
    public MedsViewModel(MedicationRepository medications, GeminiRepository geminiRepository) {
        this.medications = medications;
        this.geminiRepository = geminiRepository;
        allMedications = medications.all();
    }

    public GeminiRepository getGeminiRepository() { return geminiRepository; }

    public LiveData<List<Medication>> getAllMedications() { return allMedications; }

    public void insertMedication(Medication m) {
        disposables.add(medications.save(m).subscribeOn(Schedulers.io())
                .subscribe(() -> { }, e -> AppLog.error(TAG, "Medication not saved", e)));
    }

    public void deleteMedication(Medication m) {
        // The deletion is logged; the next sync removes it from the backup and other phones.
        disposables.add(medications.delete(m).subscribeOn(Schedulers.io())
                .subscribe(() -> { }, e -> AppLog.error(TAG, "Medication not deleted", e)));
    }

    public Completable deleteMedicationCompletable(Medication m) {
        return medications.delete(m);
    }

    /** Adds a TAKEN or SKIPPED entry to the medication's history. */
    public void recordHistory(Medication m, String action) {
        disposables.add(medications.recordHistory(m, action).subscribeOn(Schedulers.io())
                .subscribe(() -> { }, e -> AppLog.error(TAG, "History not saved", e)));
    }

    /** Notes how a take counted its pill, for a later un-take. */
    public void noteTaken(Medication m, DoseTaking.Result result) {
        medications.noteTaken(m, result);
    }

    /** Undo of a take restored from a copy. */
    public void forgetTake(Medication m) {
        medications.forgetTake(m);
    }

    /** One dose back to not taken; a pill goes back only if one was used. */
    public void untakeOne(Medication m) {
        medications.untakeOne(m);
    }

    /** Removes the newest {@code action} entry from the history (Undo). */
    public void undoHistory(Medication m, String action) {
        disposables.add(medications.undoHistory(m, action).subscribeOn(Schedulers.io())
                .subscribe(() -> { }, e -> AppLog.error(TAG, "History not undone", e)));
    }

    @Override
    protected void onCleared() {
        disposables.clear();
    }
}
