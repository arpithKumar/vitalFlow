package com.vitalflow.app.data.repository;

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

    @Inject
    public CycleRepository(AppDao dao) {
        this.dao = dao;
    }

    /** All logs, newest first; follows every change. */
    public LiveData<List<PeriodLog>> all() {
        return dao.observeAllLogs();
    }

    public Single<List<PeriodLog>> allOnce() {
        return dao.getAllLogsSync();
    }

    public Single<List<PeriodLog>> lastThreeCycles() {
        return dao.getLast3CyclesSync();
    }

    public Completable save(PeriodLog log) {
        return dao.insertPeriodLog(log);
    }

    /** Removes a day's log (also from the cloud backup at the next sync). */
    public Completable delete(String date) {
        return dao.deletePeriodLog(date);
    }
}
