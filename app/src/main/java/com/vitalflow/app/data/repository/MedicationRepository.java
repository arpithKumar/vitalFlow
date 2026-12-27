package com.vitalflow.app.data.repository;

import androidx.lifecycle.Transformations;
import com.vitalflow.app.data.people.CurrentPerson;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.utils.DateKeys;

import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;

/** Medications and their history. Screens use this, never the DAO. */
@Singleton
public class MedicationRepository {

    private final AppDao dao;
    private final PillLedger pills;
    private final CurrentPerson person;

    @Inject
    public MedicationRepository(AppDao dao, @ApplicationContext Context context, CurrentPerson person) {
        this.dao = dao;
        this.person = person;
        SharedPreferences prefs = context.getSharedPreferences("pill_ledger", Context.MODE_PRIVATE);
        this.pills = new PillLedger(new PillLedger.Store() {
            @Override
            public int get(String key) {
                return prefs.getInt(key, 0);
            }

            @Override
            public void put(String key, int value) {
                if (value <= 0) prefs.edit().remove(key).apply();
                else prefs.edit().putInt(key, value).apply();
            }
        });
    }

    /** Notes the result of a take, so a later un-take gives back a pill only if one was used. */
    public void noteTaken(Medication med, DoseTaking.Result result) {
        if (result == DoseTaking.Result.TAKEN_WITHOUT_PILL) pills.takenWithoutPill(med.getId(), DateKeys.today());
    }

    /** Undo of a take that is restored from a copy: only forgets how its pill was counted. */
    public void forgetTake(Medication med) {
        pills.untakeUsedPill(med.getId(), DateKeys.today());
    }

    /** Un-takes one dose today: the count goes down, and the pill goes back only if one was used. */
    public void untakeOne(Medication med) {
        if (med.getTimesTakenToday() <= 0) return;
        DoseTaking.untakeOne(med, pills.untakeUsedPill(med.getId(), DateKeys.today()));
    }

    public LiveData<List<Medication>> all() {
        return Transformations.switchMap(person.id(), dao::getAllMedications);
    }

    public Single<List<Medication>> allOnce() {
        return dao.getMedicationsSync(person.get());
    }

    /** One person's medicines ({@link com.vitalflow.app.data.people.Person#YOU} for yours). */
    public LiveData<List<Medication>> allOf(String personId) {
        return dao.getAllMedications(personId);
    }

    public Single<List<Medication>> allOnceOf(String personId) {
        return dao.getMedicationsSync(personId);
    }

    /** Everyone's medicines (reminders, backup). */
    public Single<List<Medication>> everyoneOnce() {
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
        MedicationHistory entry = new MedicationHistory(med.getId(), med.getName(), action);
        entry.personId = med.getPersonId();
        return dao.insertMedicationHistory(entry);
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
                .flatMapCompletable(med -> {
                    DoseTaking.Result result = DoseTaking.takeOne(med);
                    if (result == DoseTaking.Result.NOT_TAKEN) return Completable.complete();
                    noteTaken(med, result);
                    return save(med).andThen(recordHistory(med, "TAKEN"));
                });
    }

    /** Every taken/skipped entry since {@code since} (epoch ms), newest first. */
    public Single<List<MedicationHistory>> historySince(long since) {
        return dao.getMedicationHistorySince(person.get(), since);
    }

    /** The history of one medication, or of all when {@code medId} is null, newest first. */
    public Single<List<MedicationHistory>> history(@Nullable String medId) {
        return medId != null ? dao.getHistoryForMed(medId) : dao.getAllMedicationHistory(person.get());
    }

    /** One person's latest taken/skipped entries, newest first. */
    public Single<List<MedicationHistory>> historyOf(String personId) {
        return dao.getAllMedicationHistory(personId);
    }
}
