package com.vitalflow.app.data.repository;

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

    @Inject
    public VitalsRepository(AppDao dao) {
        this.dao = dao;
    }

    public LiveData<List<Vital>> all() {
        return dao.getAllVitals();
    }

    public Single<List<Vital>> allOnce() {
        return dao.getAllVitalsSync();
    }

    public LiveData<Vital> latest(String type) {
        return dao.getLatestVital(type);
    }

    public Completable save(Vital vital) {
        return dao.insertVital(vital);
    }

    /** Deletes a reading everywhere (here, the backup, other phones). {@link #save} brings it back. */
    public Completable delete(Vital vital) {
        return dao.deleteVital(vital);
    }
}
