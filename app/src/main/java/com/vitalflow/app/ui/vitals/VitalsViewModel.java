package com.vitalflow.app.ui.vitals;


import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.data.repository.VitalsRepository;

import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

@HiltViewModel
public class VitalsViewModel extends ViewModel {

    private final VitalsRepository vitals;
    private final LiveData<List<Vital>> allVitals;
    private final CompositeDisposable disposables = new CompositeDisposable();

    @Inject
    public VitalsViewModel(VitalsRepository vitals) {
        this.vitals = vitals;
        this.allVitals = vitals.all();
    }

    public LiveData<List<Vital>> getAllVitals() {
        return allVitals;
    }

    public void insertVital(Vital vital) {
        disposables.add(
                vitals.save(vital)
                        .subscribeOn(Schedulers.io())
                        .subscribe(() -> { }, e -> AppLog.error("VitalsViewModel", "Reading not saved", e))
        );
    }

    /** Deletes a reading; {@code onDone} runs on the main thread (to offer Undo). */
    public void deleteVital(Vital vital, Runnable onDone) {
        disposables.add(
                vitals.delete(vital)
                        .subscribeOn(Schedulers.io())
                        .observeOn(io.reactivex.rxjava3.android.schedulers.AndroidSchedulers.mainThread())
                        .subscribe(onDone::run, e -> AppLog.error("VitalsViewModel", "Reading not deleted", e))
        );
    }

    @Override
    protected void onCleared() {
        disposables.clear();
    }
}