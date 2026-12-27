package com.vitalflow.app.ui.history;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.repository.DailyHealthRepository;

import java.time.LocalDate;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;

/** The day rows a Steps or Sleep history page shows: the period on screen and the one before it. */
@HiltViewModel
public class GoalHistoryViewModel extends ViewModel {

    private final MutableLiveData<LocalDate[]> range = new MutableLiveData<>();
    private final LiveData<List<DailyHealth>> days;

    @Inject
    public GoalHistoryViewModel(DailyHealthRepository repository) {
        days = Transformations.switchMap(range, r -> repository.yourDaysBetween(r[0].toString(), r[1].toString()));
    }

    /** The days from {@code from} to {@code to}, both included. */
    void show(LocalDate from, LocalDate to) {
        LocalDate[] now = range.getValue();
        if (now != null && now[0].equals(from) && now[1].equals(to)) return;
        range.setValue(new LocalDate[]{from, to});
    }

    LiveData<List<DailyHealth>> days() {
        return days;
    }
}
