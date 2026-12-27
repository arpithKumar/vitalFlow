package com.vitalflow.app.data.repository;

import com.vitalflow.app.data.people.Person;
import androidx.lifecycle.Transformations;
import com.vitalflow.app.data.people.CurrentPerson;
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
    private final CurrentPerson person;

    @Inject
    public DailyHealthRepository(AppDao dao, CurrentPerson person) {
        this.dao = dao;
        this.person = person;
    }

    public LiveData<DailyHealth> day(String date) {
        return Transformations.switchMap(person.id(), p -> dao.getDailyHealth(p, date));
    }

    public Maybe<DailyHealth> dayOnce(String date) {
        return dao.getDailyHealthSync(person.get(), date);
    }

    /** The day's row as a list (empty when nothing was logged). */
    public Single<List<DailyHealth>> dayAsList(String date) {
        return dao.getDailyHealthListSync(person.get(), date);
    }

    public Single<List<DailyHealth>> lastSevenDays() {
        return dao.getLastSevenDaysSync(person.get());
    }

    public Single<List<DailyHealth>> lastSevenDaysOf(String personId) {
        return dao.getLastSevenDaysSync(personId);
    }

    public Single<List<DailyHealth>> lastThirtyDays() {
        return dao.getLast30DaysSync(person.get());
    }

    /** Days whose date starts with {@code monthPrefix} ("2026-11"). */
    public Single<List<DailyHealth>> month(String monthPrefix) {
        return dao.getDailyHealthForMonthSync(person.get(), monthPrefix);
    }

    /** One person's days in a month ({@link Person#YOU} for yours). */
    public Single<List<DailyHealth>> monthOf(String personId, String monthPrefix) {
        return dao.getDailyHealthForMonthSync(personId, monthPrefix);
    }

    /** Every day from {@code from} to {@code to} (ISO keys, both included) that has a row, oldest first. */
    public LiveData<List<DailyHealth>> between(String from, String to) {
        return Transformations.switchMap(person.id(), p -> dao.getDaysBetween(p, from, to));
    }

    /** Your own days only (steps and sleep come from this phone's sensors and stay yours). */
    public LiveData<List<DailyHealth>> yourDaysBetween(String from, String to) {
        return dao.getDaysBetween(Person.YOU, from, to);
    }

    public Maybe<DailyHealth> yourDayOnce(String date) {
        return dao.getDailyHealthSync(Person.YOU, date);
    }

    /** Your own day (steps and sleep). */
    public LiveData<DailyHealth> yourDay(String date) {
        return dao.getDailyHealth(Person.YOU, date);
    }

    public Completable addWater(String date, int ml, int goalMl) {
        return dao.addWater(person.get(), date, ml, goalMl, System.currentTimeMillis());
    }

    public Completable resetWater(String date, int goalMl) {
        return dao.resetWater(person.get(), date, goalMl, System.currentTimeMillis());
    }

    public Completable setWaterGoal(String date, int goalMl) {
        return dao.setWaterGoal(person.get(), date, goalMl, System.currentTimeMillis());
    }

    /** Steps from this phone (sensor or Health Connect): always yours, kept only when higher. */
    public Completable yourSteps(String date, long steps, int yourGoalMl) {
        return dao.applyHealthConnect(date, steps, null, yourGoalMl, System.currentTimeMillis());
    }

    /** Sleep from Health Connect: always yours; a night you logged yourself stays as you logged it. */
    public Completable yourSleep(String date, String sleep, int yourGoalMl) {
        return dao.applyHealthConnect(date, null, sleep, yourGoalMl, System.currentTimeMillis());
    }

    public Completable setMood(String date, int mood, int goalMl) {
        return dao.setMood(person.get(), date, mood, goalMl, System.currentTimeMillis());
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
        day.setPersonId(person.get());
        return dao.insertDailyHealth(day);
    }
}
