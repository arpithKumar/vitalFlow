package com.vitalflow.app.data.fitness;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import com.vitalflow.app.data.people.CurrentPerson;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Workouts, routines and exercises for whoever is shown (you or a family member tracking Fitness).
 * Screens use this, never the DAO. Results arrive on the io thread; callers observe on main.
 */
@Singleton
public class FitnessRepository {

    private final FitnessDao dao;
    private final CurrentPerson person;
    private final FitnessSettings settings;

    private final io.reactivex.rxjava3.disposables.CompositeDisposable disposables =
            new io.reactivex.rxjava3.disposables.CompositeDisposable();

    @Inject
    public FitnessRepository(FitnessDao dao, CurrentPerson person, FitnessSettings settings) {
        this.dao = dao;
        this.person = person;
        this.settings = settings;
    }

    public String personId() {
        return person.get();
    }

    // ---- Observed ----
    public LiveData<List<Workout>> workouts() {
        return Transformations.switchMap(person.id(), dao::observeWorkouts);
    }

    public LiveData<List<Routine>> routines() {
        return Transformations.switchMap(person.id(), dao::observeRoutines);
    }

    public LiveData<List<WorkoutSet>> allSets() {
        return Transformations.switchMap(person.id(), dao::observeAllSets);
    }

    public LiveData<Workout> going() {
        return Transformations.switchMap(person.id(), dao::observeGoing);
    }

    public LiveData<Workout> workout(String id) {
        return dao.observeWorkout(id);
    }

    public LiveData<List<WorkoutSet>> sets(String workoutId) {
        return dao.observeSets(workoutId);
    }

    public LiveData<List<CustomExercise>> customExercises() {
        return dao.observeExercises();
    }

    // ---- One-shots ----
    public Single<List<Workout>> workoutsNow() {
        return dao.getWorkoutsSync(person.get()).subscribeOn(Schedulers.io());
    }

    /** Yours only (the assistant, reminders, the report for you). */
    public Single<List<Workout>> workoutsOf(String personId) {
        return dao.getWorkoutsSync(personId).subscribeOn(Schedulers.io());
    }

    public Single<List<WorkoutSet>> setsOf(String personId) {
        return dao.getAllSetsSync(personId).subscribeOn(Schedulers.io());
    }

    public Single<List<Routine>> routinesNow() {
        return dao.getRoutinesSync(person.get()).subscribeOn(Schedulers.io());
    }

    public Maybe<Routine> routine(String id) {
        return dao.getRoutine(id).subscribeOn(Schedulers.io());
    }

    public Single<List<CustomExercise>> customExercisesNow() {
        return dao.getExercisesSync().subscribeOn(Schedulers.io());
    }

    public Single<List<WorkoutSet>> setsNow(String workoutId) {
        return dao.getSetsSync(workoutId).subscribeOn(Schedulers.io());
    }

    public Single<List<WorkoutSet>> setsOfExercise(String exerciseId) {
        return dao.getSetsOfExerciseSync(person.get(), exerciseId).subscribeOn(Schedulers.io());
    }

    // ---- Workouts ----

    /**
     * Starts a workout for whoever is shown, from a routine (sets pre-filled from last time) or empty.
     * A workout already going is returned instead, so there is never more than one.
     */
    public Single<Workout> start(@Nullable Routine routine, String emptyName) {
        String who = person.get();
        return Single.fromCallable(() -> {
            Workout going = dao.getGoing(who).blockingGet();
            if (going != null) return going;
            Workout w = Workout.start(who, routine != null ? routine.name : emptyName,
                    routine != null ? routine.id : null, System.currentTimeMillis());
            dao.saveWorkout(w).blockingAwait();
            if (routine != null) {
                List<WorkoutSet> plan = WorkoutPlan.fromRoutine(w, RoutineStep.decode(routine.steps),
                        dao.getWorkoutsSync(who).blockingGet(), dao.getAllSetsSync(who).blockingGet());
                for (WorkoutSet s : plan) dao.saveSet(s).blockingAwait();
            }
            return w;
        }).subscribeOn(Schedulers.io());
    }

    /** Adds exercises at the end of a workout, pre-filled from last time (else 3 × 10). */
    public Completable addExercises(Workout workout, List<String[]> idsAndNames) {
        return Completable.fromAction(() -> {
            List<WorkoutSet> current = dao.getSetsSync(workout.id).blockingGet();
            int pos = 0;
            for (WorkoutSet s : current) pos = Math.max(pos, s.position + 1);
            List<Workout> past = dao.getWorkoutsSync(workout.personId).blockingGet();
            List<WorkoutSet> pastSets = dao.getAllSetsSync(workout.personId).blockingGet();
            for (String[] e : idsAndNames) {
                boolean doneBefore = !LastTime.of(e[0], past, pastSets).isEmpty();
                // Done before: the same sets as last time. Never done: three sets of ten to start with.
                for (WorkoutSet set : WorkoutPlan.forExercise(workout, e[0], e[1], pos, doneBefore ? 0 : 3, 10,
                        past, pastSets)) {
                    dao.saveSet(set).blockingAwait();
                }
                pos++;
            }
        }).subscribeOn(Schedulers.io());
    }

    public Completable addSet(Workout workout, List<WorkoutSet> ofExercise) {
        return Completable.fromAction(() -> {
            WorkoutSet last = ofExercise.get(ofExercise.size() - 1);
            WorkoutSet next = WorkoutSet.plan(workout, last.exerciseId, last.exerciseName, last.position,
                    last.setIndex + 1, last.reps, last.weightKg);
            dao.saveSet(next).blockingAwait();
        }).subscribeOn(Schedulers.io());
    }

    public Completable saveSet(WorkoutSet set) {
        return dao.saveSet(set).subscribeOn(Schedulers.io());
    }

    public Completable deleteSet(WorkoutSet set) {
        return dao.deleteSet(set.id).subscribeOn(Schedulers.io());
    }

    /** Removes every set of one exercise from a workout. */
    public Completable removeExercise(Workout workout, int position) {
        return Completable.fromAction(() -> {
            for (WorkoutSet s : dao.getSetsSync(workout.id).blockingGet()) {
                if (s.position == position) dao.deleteSet(s.id).blockingAwait();
            }
        }).subscribeOn(Schedulers.io());
    }

    /** Ends a workout; unticked sets are dropped. Returns what to show on "Workout done". */
    public Single<Finished> finish(Workout workout) {
        return Single.fromCallable(() -> {
            List<WorkoutSet> sets = dao.getSetsSync(workout.id).blockingGet();
            List<WorkoutSet> before = new ArrayList<>();
            for (WorkoutSet s : dao.getAllSetsSync(workout.personId).blockingGet()) {
                if (!s.workoutId.equals(workout.id)) before.add(s);
            }
            Map<String, Double> bests = PersonalBests.heaviest(before);
            List<WorkoutSet> kept = new ArrayList<>();
            for (WorkoutSet s : sets) {
                if (s.done) kept.add(s);
                else dao.deleteSet(s.id).blockingAwait();
            }
            workout.endedAt = System.currentTimeMillis();
            dao.saveWorkout(workout).blockingAwait();
            WorkoutSummary summary = WorkoutSummary.of(workout, kept, bests);
            Routine routine = workout.routineId == null ? null : dao.getRoutine(workout.routineId).blockingGet();
            // Judged on every set listed (before unticked ones were dropped), so stopping early isn't a change.
            boolean changed = routine != null && WorkoutPlan.routineChanged(RoutineStep.decode(routine.steps), sets);
            return new Finished(workout, summary, kept, changed ? routine : null);
        }).subscribeOn(Schedulers.io());
    }

    /** Throws a workout away (Discard while going). */
    public Completable discard(Workout workout) {
        return Completable.fromAction(() -> dao.deleteWorkoutBlocking(workout.id)).subscribeOn(Schedulers.io());
    }

    public Completable delete(Workout workout) {
        return discard(workout);
    }

    public Completable saveWorkout(Workout workout) {
        return dao.saveWorkout(workout).subscribeOn(Schedulers.io());
    }

    /** Saves without anyone waiting (a note kept as the screen closes). */
    public void saveWorkoutLater(Workout workout) {
        disposables.add(saveWorkout(workout).subscribe(() -> { },
                e -> com.vitalflow.app.utils.AppLog.error("FitnessRepository", "Workout not saved", e)));
    }

    // ---- Routines ----
    public Completable saveRoutine(Routine routine) {
        return dao.saveRoutine(routine).subscribeOn(Schedulers.io());
    }

    public Routine newRoutine(String name) {
        return Routine.create(person.get(), name, System.currentTimeMillis());
    }

    /** Deleting a routine keeps every workout done from it. */
    public Completable deleteRoutine(Routine routine) {
        return dao.deleteRoutine(routine.id).subscribeOn(Schedulers.io());
    }

    /** "Update the Legs routine": its exercises become what was just done. */
    public Completable updateRoutineFrom(Routine routine, List<WorkoutSet> done) {
        routine.steps = RoutineStep.encode(WorkoutPlan.stepsFrom(done, RoutineStep.decode(routine.steps),
                settings.restSeconds()));
        return saveRoutine(routine);
    }

    // ---- Exercises ----
    public Completable saveExercise(CustomExercise exercise) {
        return dao.saveExercise(exercise).subscribeOn(Schedulers.io());
    }

    /** What "Workout done" shows; {@code routineToUpdate} is set when the exercises changed. */
    public record Finished(Workout workout, WorkoutSummary summary, List<WorkoutSet> sets,
                           @Nullable Routine routineToUpdate) {
    }
}
