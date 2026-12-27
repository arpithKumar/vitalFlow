package com.vitalflow.app.data.repository;

import androidx.lifecycle.Transformations;
import com.vitalflow.app.data.people.CurrentPerson;
import androidx.lifecycle.LiveData;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.Vital;

import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;

/** Vitals: heart rate, blood pressure, SpO2, weight (typed in or from Health Connect). */
@Singleton
public class VitalsRepository {

    private final AppDao dao;
    private final CurrentPerson person;

    @Inject
    public VitalsRepository(AppDao dao, CurrentPerson person) {
        this.dao = dao;
        this.person = person;
    }

    public LiveData<List<Vital>> all() {
        return Transformations.switchMap(person.id(), dao::getAllVitals);
    }

    public Single<List<Vital>> allOnce() {
        return dao.getVitalsSync(person.get());
    }

    public Single<List<Vital>> allOnceOf(String personId) {
        return dao.getVitalsSync(personId);
    }

    public LiveData<Vital> latest(String type) {
        return Transformations.switchMap(person.id(), p -> dao.getLatestVital(p, type));
    }

    /** Saves a reading as it is (Health Connect's are yours; an undone delete keeps its person). */
    public Completable save(Vital vital) {
        return dao.insertVital(vital);
    }

    /** A new reading typed or spoken: it belongs to whoever is shown. */
    public Completable add(Vital vital) {
        vital.setPersonId(person.get());
        return dao.insertVital(vital);
    }

    /** Deletes a reading everywhere (here, the backup, other phones). {@link #save} brings it back. */
    public Completable delete(Vital vital) {
        return dao.deleteVital(vital);
    }
}
