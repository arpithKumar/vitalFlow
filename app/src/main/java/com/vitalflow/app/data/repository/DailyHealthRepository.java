package com.vitalflow.app.data.repository;

import androidx.lifecycle.LiveData;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.DailyHealth;

import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;

/** One row per day: water, steps, sleep, mood. Dates are ISO keys (utils/DateKeys). */
@Singleton
public class DailyHealthRepository {

    private final AppDao dao;

    @Inject
    public DailyHealthRepository(AppDao dao) {
        this.dao = dao;
    }

    public LiveData<DailyHealth> day(String date) {
        return dao.getDailyHealth(date);
    }

    public Maybe<DailyHealth> dayOnce(String date) {
        return dao.getDailyHealthSync(date);
    }

    /** The day's row as a list (empty when nothing was logged). */
    public Single<List<DailyHealth>> dayAsList(String date) {
        return dao.getDailyHealthListSync(date);
    }

    public Single<List<DailyHealth>> lastSevenDays() {
        return dao.getLastSevenDaysSync();
    }

    public Single<List<DailyHealth>> lastThirtyDays() {
        return dao.getLast30DaysSync();
    }

    /** Days whose date starts with {@code monthPrefix} ("2026-11"). */
    public Single<List<DailyHealth>> month(String monthPrefix) {
        return dao.getDailyHealthForMonthSync(monthPrefix);
    }

    /** Every day from {@code from} to {@code to} (ISO keys, both included) that has a row, oldest first. */
    public LiveData<List<DailyHealth>> between(String from, String to) {
        return dao.getDaysBetween(from, to);
    }

    /** A night the person logged, on the morning they woke up ({@code date}). */
    public Completable logSleep(String date, String duration, String start, String end, int goalMl) {
        return dao.logSleep(date, duration, start, end, goalMl, System.currentTimeMillis());
    }

    /** Removes the person's own entry for a night. */
    public Completable clearSleep(String date) {
        return dao.clearSleepOfDay(date, System.currentTimeMillis());
    }

    public Completable save(DailyHealth day) {
        return dao.insertDailyHealth(day);
    }
}
