package com.vitalflow.app.data.repository;

import androidx.lifecycle.Transformations;
import com.vitalflow.app.data.people.CurrentPerson;
import androidx.lifecycle.LiveData;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.PeriodLog;

import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;

/** Period logs (one per day). */
@Singleton
public class CycleRepository {

    private final AppDao dao;
    private final CurrentPerson person;

    @Inject
    public CycleRepository(AppDao dao, CurrentPerson person) {
        this.dao = dao;
        this.person = person;
    }

    /** All logs, newest first; follows every change. */
    public LiveData<List<PeriodLog>> all() {
        return Transformations.switchMap(person.id(), dao::observeAllLogs);
    }

    public Single<List<PeriodLog>> allOnce() {
        return dao.getAllLogsSync(person.get());
    }

    public Single<List<PeriodLog>> allOnceOf(String personId) {
        return dao.getAllLogsSync(personId);
    }

    public Completable save(PeriodLog log) {
        log.personId = person.get();
        return dao.insertPeriodLog(log);
    }

    /** Removes a day's log (also from the cloud backup at the next sync). */
    public Completable delete(String date) {
        return dao.deletePeriodLog(person.get(), date);
    }
}
