package com.vitalflow.app.data.repository;

import androidx.lifecycle.LiveData;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.FoodLog;

import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;

/** Meals logged by photo, voice or by hand. */
@Singleton
public class FoodRepository {

    private final AppDao dao;

    @Inject
    public FoodRepository(AppDao dao) {
        this.dao = dao;
    }

    public LiveData<List<FoodLog>> day(String date) {
        return dao.getFoodLogsForDate(date);
    }

    public LiveData<Integer> caloriesFor(String date) {
        return dao.getTotalCaloriesForDate(date);
    }

    public Single<List<FoodLog>> dayOnce(String date) {
        return dao.getFoodLogsSync(date);
    }

    /** Meals from {@code startDate} (ISO) until today; follows every change. */
    public LiveData<List<FoodLog>> since(String startDate) {
        return dao.observeFoodLogsFromDate(startDate);
    }

    public Completable save(FoodLog log) {
        return dao.insertFoodLog(log);
    }

    public Completable delete(FoodLog log) {
        return dao.deleteFoodLog(log);
    }
}
