package com.vitalflow.app.data.repository;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.MedicationHistory;

import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;

/** Medications and their history. Screens use this, never the DAO. */
@Singleton
public class MedicationRepository {

    private final AppDao dao;

    @Inject
    public MedicationRepository(AppDao dao) {
        this.dao = dao;
    }

    public LiveData<List<Medication>> all() {
        return dao.getAllMedications();
    }

    public Single<List<Medication>> allOnce() {
        return dao.getAllMedicationsSync();
    }

    public Single<Medication> byId(String id) {
        return dao.getMedicationById(id);
    }

    public Completable save(Medication med) {
        return dao.insertMedication(med);
    }

    public Completable delete(Medication med) {
        return dao.deleteMedication(med);
    }

    /** Adds a TAKEN or SKIPPED entry to the medication's history. */
    public Completable recordHistory(Medication med, String action) {
        return dao.insertMedicationHistory(new MedicationHistory(med.getId(), med.getName(), action));
    }

    /** Takes back the newest TAKEN or SKIPPED entry (when the person taps Undo). */
    public Completable undoHistory(Medication med, String action) {
        return dao.removeLatestHistory(med.getId(), action);
    }

    /**
     * Marks one dose taken from the latest saved copy, like the notification's "Taken" button: no
     * change when today's doses are all taken; otherwise saved and recorded in the history.
     */
    public Completable markTaken(String medId) {
        return dao.getMedicationById(medId)
                .flatMapCompletable(med -> DoseTaking.takeOne(med)
                        ? save(med).andThen(recordHistory(med, "TAKEN"))
                        : Completable.complete());
    }

    /** The history of one medication, or of all when {@code medId} is null, newest first. */
    public Single<List<MedicationHistory>> history(@Nullable String medId) {
        return medId != null ? dao.getHistoryForMed(medId) : dao.getAllMedicationHistory();
    }
}
