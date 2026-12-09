package com.vitalflow.app.ui.period;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.repository.CycleRepository;
import com.vitalflow.app.data.repository.DailyHealthRepository;
import com.vitalflow.app.data.repository.FoodRepository;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.data.repository.MedicationRepository;

import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;

@HiltViewModel
public class PeriodViewModel extends ViewModel {

    private final CycleRepository cycle;
    private final FoodRepository food;
    private final DailyHealthRepository days;
    private final MedicationRepository medications;
    private final GeminiRepository geminiRepository;
    private final CompositeDisposable disposables = new CompositeDisposable();

    @Inject
    public PeriodViewModel(CycleRepository cycle, FoodRepository food, DailyHealthRepository days,
                           MedicationRepository medications, GeminiRepository geminiRepository) {
        this.cycle = cycle;
        this.food = food;
        this.days = days;
        this.medications = medications;
        this.geminiRepository = geminiRepository;
    }

    public GeminiRepository getGeminiRepository() { return geminiRepository; }

    /** All period logs; updates on every change, also from sync or a restore. */
    public LiveData<List<PeriodLog>> getLogs() { return cycle.all(); }
    public Single<List<FoodLog>> getFoodLogsSync(String date) { return food.dayOnce(date); }
    public Single<List<DailyHealth>> getDailyHealthListSync(String date) { return days.dayAsList(date); }
    public Single<List<Medication>> getAllMedicationsSync() { return medications.allOnce(); }

    public Completable insertPeriodLogCompletable(PeriodLog log) {
        return cycle.save(log);
    }

    public Completable deletePeriodLog(String date) {
        return cycle.delete(date);
    }

    @Override
    protected void onCleared() {
        disposables.clear();
    }
}
