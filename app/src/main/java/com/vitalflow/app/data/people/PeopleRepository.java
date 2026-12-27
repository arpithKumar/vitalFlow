package com.vitalflow.app.data.people;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.SyncDeletion;
import com.vitalflow.app.data.entity.Vital;

import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;

/** The people you added, and who is being shown. With nobody added the app is exactly as before. */
@Singleton
public class PeopleRepository {

    private final com.vitalflow.app.data.fitness.FitnessDao fitness;
    private final AppDao dao;
    private final CurrentPerson current;
    private final LiveData<List<Person>> people;
    private final MediatorLiveData<Shown> shown = new MediatorLiveData<>();

    /** Who the screens show: {@code person} null means you. {@code anyone} is false when nobody was added. */
    public record Shown(@Nullable Person person, boolean anyone) {
        public boolean isYou() {
            return person == null;
        }
    }

    @Inject
    public PeopleRepository(AppDao dao, com.vitalflow.app.data.fitness.FitnessDao fitness, CurrentPerson current) {
        this.dao = dao;
        this.fitness = fitness;
        this.current = current;
        this.people = dao.observePeople();
        shown.addSource(people, list -> update());
        shown.addSource(current.id(), id -> update());
    }

    private void update() {
        List<Person> list = people.getValue();
        if (list == null) return;
        String id = current.get();
        Person match = null;
        for (Person p : list) if (p.id.equals(id)) match = p;
        // The person shown was removed (here or on another phone): back to you.
        if (match == null && !id.isEmpty()) current.reset();
        Shown next = new Shown(match, !list.isEmpty());
        if (!next.equals(shown.getValue())) shown.setValue(next);
    }

    public LiveData<List<Person>> people() {
        return people;
    }

    public LiveData<Shown> shown() {
        return shown;
    }

    /** The person shown right now, or null for you (main thread value; may lag a moment after start). */
    @Nullable
    public Person shownNow() {
        Shown s = shown.getValue();
        return s != null ? s.person() : null;
    }

    public Single<List<Person>> peopleOnce() {
        return dao.getPeopleSync();
    }

    public void show(@Nullable Person person) {
        current.set(person == null ? Person.YOU : person.id);
    }

    public Completable save(Person person) {
        return dao.insertPerson(person);
    }

    /** Removes a person and everything logged for them, here and from the backup. */
    public Completable remove(Person person) {
        String id = person.id;
        return Single.zip(dao.getMedicationsSync(id), dao.getVitalsSync(id), dao.getEveryMedicationHistorySync(id),
                        dao.getAllDailyHealthSync(id), dao.getAllLogsSync(id), Records::new)
                .flatMapCompletable(r -> {
                    List<Completable> steps = new ArrayList<>();
                    for (Medication m : r.meds) steps.add(dao.deleteMedication(m));
                    for (Vital v : r.vitals) steps.add(dao.deleteVital(v));
                    for (MedicationHistory h : r.history) {
                        steps.add(dao.logDeletion(SyncDeletion.MEDICATION_HISTORY, h.syncId)
                                .andThen(dao.removeMedicationHistory(h.syncId)));
                    }
                    for (DailyHealth d : r.days) steps.add(dao.deleteDailyHealth(id, d.getDate()));
                    for (PeriodLog p : r.periods) steps.add(dao.deletePeriodLog(id, p.date));
                    steps.add(Completable.fromAction(() -> fitness.deleteEverythingOfBlocking(id)));
                    steps.add(dao.logDeletion(SyncDeletion.PEOPLE, id).andThen(dao.removePerson(id)));
                    return Completable.concat(steps);
                })
                .doOnComplete(() -> {
                    if (current.get().equals(id)) current.reset();
                });
    }

    private record Records(List<Medication> meds, List<Vital> vitals, List<MedicationHistory> history,
                           List<DailyHealth> days, List<PeriodLog> periods) {
    }
}
