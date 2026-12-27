package com.vitalflow.app.ui.home;


import com.vitalflow.app.utils.Goals;
import com.vitalflow.app.data.people.Person;
import com.vitalflow.app.data.people.PeopleRepository;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.data.repository.DailyHealthRepository;
import com.vitalflow.app.data.repository.FoodRepository;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.data.repository.MedicationRepository;
import com.vitalflow.app.data.repository.VitalsRepository;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.repository.CycleRepository;
import com.vitalflow.app.utils.DateKeys;

import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

@HiltViewModel
public class HomeViewModel extends ViewModel {

    private static final String TAG = "HomeViewModel";

    private final MedicationRepository medications;
    private final DailyHealthRepository days;
    private final FoodRepository food;
    private final VitalsRepository vitals;
    private final CycleRepository cycle;
    private final PeopleRepository people;
    private final GeminiRepository geminiRepository;
    private final CompositeDisposable disposables = new CompositeDisposable();

    private final LiveData<List<Medication>> allMedications;
    private final LiveData<Vital> latestHeartRate;

    private final MutableLiveData<String> currentDate = new MutableLiveData<>();
    private final LiveData<DailyHealth> dailyHealth;
    private final LiveData<List<FoodLog>> foodLogs;
    private final LiveData<Integer> totalCalories;
    private final LiveData<List<FoodLog>> weekFood;

    @Inject
    public HomeViewModel(MedicationRepository medications, DailyHealthRepository days, FoodRepository food,
                         VitalsRepository vitals, CycleRepository cycle, GeminiRepository geminiRepository,
                         PeopleRepository people) {
        this.people = people;
        this.cycle = cycle;
        this.medications = medications;
        this.days = days;
        this.food = food;
        this.vitals = vitals;
        this.geminiRepository = geminiRepository;
        allMedications = medications.all();
        latestHeartRate = vitals.latest("Heart Rate");
        dailyHealth = Transformations.switchMap(currentDate, days::day);
        foodLogs = Transformations.switchMap(currentDate, food::day);
        totalCalories = Transformations.switchMap(currentDate, food::caloriesFor);
        // The 7 days ending on the shown date, for the weekly calorie chart.
        weekFood = Transformations.switchMap(currentDate, date -> {
            java.time.LocalDate day = DateKeys.parseDay(date);
            return food.since(DateKeys.day((day != null ? day : java.time.LocalDate.now()).minusDays(6)));
        });
    }

    public PeopleRepository people() {
        return people;
    }

    /** Today's water goal of whoever is shown: yours is the setting, others' is on their record. */
    public int waterGoal(android.content.Context context) {
        Person p = people.shownNow();
        return p == null ? Goals.water(context) : p.waterGoalMl;
    }

    public Completable addWater(String date, int ml, int goalMl) {
        return days.addWater(date, ml, goalMl);
    }

    public Completable resetWater(String date, int goalMl) {
        return days.resetWater(date, goalMl);
    }

    public Completable setMood(String date, int mood, int goalMl) {
        return days.setMood(date, mood, goalMl);
    }

    /** Sets the water goal of whoever is shown, from today on. */
    public Completable setWaterGoal(android.content.Context context, String date, int goalMl) {
        Person p = people.shownNow();
        Completable setting;
        if (p == null) {
            Goals.setWater(context, goalMl);
            setting = Completable.complete();
        } else {
            p.waterGoalMl = goalMl;
            setting = people.save(p);
        }
        return setting.andThen(days.setWaterGoal(date, goalMl));
    }

    public Completable yourSteps(android.content.Context context, String date, long steps) {
        return days.yourSteps(date, steps, Goals.water(context));
    }

    public Completable yourSleep(android.content.Context context, String date, String sleep) {
        return days.yourSleep(date, sleep, Goals.water(context));
    }

    public void setDate(String dateKey) {
        currentDate.setValue(dateKey);
    }

    /** Re-triggers all date-dependent LiveData queries (used by pull-to-refresh). */
    public void refresh() {
        String date = currentDate.getValue();
        if (date != null) currentDate.setValue(date);
    }

    public GeminiRepository getGeminiRepository() {
        return geminiRepository;
    }

    public LiveData<List<Medication>> getAllMedications() {
        return allMedications;
    }

    public LiveData<Vital> getLatestHeartRate() {
        return latestHeartRate;
    }

    public LiveData<DailyHealth> getDailyHealth() {
        return dailyHealth;
    }

    public LiveData<List<FoodLog>> getFoodLogs() {
        return foodLogs;
    }

    public LiveData<Integer> getTotalCalories() {
        return totalCalories;
    }

    public Single<List<DailyHealth>> getLastSevenDaysSync() {
        return days.lastSevenDays();
    }

    /** One day's row, if anything was logged that day. */
    public Maybe<DailyHealth> getDayOnce(String date) {
        return days.dayOnce(date);
    }

    /** Meals of the last 7 days; updates when a meal is added or deleted. */
    public LiveData<List<FoodLog>> getWeekFood() {
        return weekFood;
    }

    public Single<List<Medication>> getAllMedicationsSync() {
        return medications.allOnce();
    }

    public void insertDailyHealth(DailyHealth dh) {
        run(days.save(dh), "Couldn't save the day");
    }

    public void insertFoodLog(FoodLog log) {
        run(food.save(log), "Couldn't save the meal");
    }

    public Completable deleteFoodLogCompletable(FoodLog log) {
        // The deletion is logged; the next sync removes it from the backup and other phones.
        return food.delete(log);
    }

    /** Marks one dose taken, like the notification's "Taken" button (see MedicationRepository). */
    public Completable markMedicationTaken(String medId) {
        return medications.markTaken(medId);
    }

    /** Today becomes a period day with medium flow, keeping any symptoms already logged for it. */
    public void logPeriodStarted(String date) {
        run(cycle.allOnce().flatMapCompletable(logs -> {
            String symptoms = "";
            for (PeriodLog log : logs) if (date.equals(log.date) && log.symptoms != null) symptoms = log.symptoms;
            return cycle.save(new PeriodLog(date, true, 2, symptoms));
        }), "Couldn't log the period");
    }

    /** Health Connect's heart rate: always yours. */
    public void insertVital(Vital v) {
        run(vitals.save(v), "Couldn't save the reading");
    }

    /** A spoken reading: saved for whoever is shown. */
    public void addVital(Vital v) {
        run(vitals.add(v), "Couldn't save the reading");
    }

    /** Saves in the background; a failure is logged instead of crashing the app. */
    private void run(Completable write, String failure) {
        disposables.add(write.subscribeOn(Schedulers.io()).subscribe(() -> { }, e -> AppLog.error(TAG, failure, e)));
    }

    @Override
    protected void onCleared() {
        disposables.clear();
    }
}
