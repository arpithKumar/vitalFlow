package com.vitalflow.app.data.fitness;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import com.vitalflow.app.data.entity.SyncDeletion;

import java.util.List;

import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;

/**
 * Workouts, their sets, routines and your own exercises. Every change records {@code updatedAt} and
 * {@code pendingSync} so the next sync uploads it; a delete leaves a deletion marker (SyncDeletion).
 */
@Dao
public interface FitnessDao {

    // ---- Deletion markers (shared table with AppDao) ----
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    Completable insertDeletion(SyncDeletion deletion);

    @Query("DELETE FROM sync_deletions WHERE collection = :collection AND docId = :docId")
    Completable clearDeletion(String collection, String docId);

    default Completable logDeletion(String collection, String docId) {
        return insertDeletion(new SyncDeletion(collection, docId, System.currentTimeMillis()));
    }

    // ---- Workouts ----
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    Completable putWorkout(Workout workout);

    default Completable saveWorkout(Workout workout) {
        workout.updatedAt = System.currentTimeMillis();
        workout.pendingSync = true;
        return clearDeletion(SyncDeletion.WORKOUTS, workout.id).andThen(putWorkout(workout));
    }

    @Query("DELETE FROM workouts WHERE id = :id")
    Completable removeWorkout(String id);

    @Query("UPDATE workouts SET pendingSync = 0 WHERE id = :id AND updatedAt = :updatedAt")
    Completable markWorkoutUploaded(String id, long updatedAt);

    @Query("SELECT * FROM workouts")
    Single<List<Workout>> getEveryWorkoutSync();

    @Query("SELECT * FROM workouts WHERE personId = :personId ORDER BY startedAt DESC")
    LiveData<List<Workout>> observeWorkouts(String personId);

    @Query("SELECT * FROM workouts WHERE personId = :personId ORDER BY startedAt DESC")
    Single<List<Workout>> getWorkoutsSync(String personId);

    @Query("SELECT * FROM workouts WHERE personId = :personId AND startedAt >= :since ORDER BY startedAt DESC")
    Single<List<Workout>> getWorkoutsSinceSync(String personId, long since);

    @Query("SELECT * FROM workouts WHERE id = :id")
    Maybe<Workout> getWorkout(String id);

    @Query("SELECT * FROM workouts WHERE id = :id")
    LiveData<Workout> observeWorkout(String id);

    /** The gym workout still going for this person, if any. */
    @Query("SELECT * FROM workouts WHERE personId = :personId AND endedAt = 0 AND source = 'app' ORDER BY startedAt DESC LIMIT 1")
    LiveData<Workout> observeGoing(String personId);

    @Query("SELECT * FROM workouts WHERE personId = :personId AND endedAt = 0 AND source = 'app' ORDER BY startedAt DESC LIMIT 1")
    Maybe<Workout> getGoing(String personId);

    // ---- Sets ----
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    Completable putSet(WorkoutSet set);

    default Completable saveSet(WorkoutSet set) {
        set.updatedAt = System.currentTimeMillis();
        set.pendingSync = true;
        return clearDeletion(SyncDeletion.WORKOUT_SETS, set.id).andThen(putSet(set));
    }

    @Query("DELETE FROM workout_sets WHERE id = :id")
    Completable removeSet(String id);

    default Completable deleteSet(String id) {
        return logDeletion(SyncDeletion.WORKOUT_SETS, id).andThen(removeSet(id));
    }

    @Query("UPDATE workout_sets SET pendingSync = 0 WHERE id = :id AND updatedAt = :updatedAt")
    Completable markSetUploaded(String id, long updatedAt);

    @Query("SELECT * FROM workout_sets")
    Single<List<WorkoutSet>> getEverySetSync();

    @Query("SELECT * FROM workout_sets WHERE workoutId = :workoutId ORDER BY position, setIndex")
    LiveData<List<WorkoutSet>> observeSets(String workoutId);

    @Query("SELECT * FROM workout_sets WHERE workoutId = :workoutId ORDER BY position, setIndex")
    Single<List<WorkoutSet>> getSetsSync(String workoutId);

    @Query("SELECT * FROM workout_sets WHERE personId = :personId")
    Single<List<WorkoutSet>> getAllSetsSync(String personId);

    @Query("SELECT * FROM workout_sets WHERE personId = :personId")
    LiveData<List<WorkoutSet>> observeAllSets(String personId);

    @Query("SELECT * FROM workout_sets WHERE personId = :personId AND exerciseId = :exerciseId")
    Single<List<WorkoutSet>> getSetsOfExerciseSync(String personId, String exerciseId);

    /** Deletes a workout, its sets and leaves markers so other phones delete them too. */
    @Transaction
    default void deleteWorkoutBlocking(String workoutId) {
        for (WorkoutSet s : getSetsSync(workoutId).blockingGet()) deleteSet(s.id).blockingAwait();
        logDeletion(SyncDeletion.WORKOUTS, workoutId).andThen(removeWorkout(workoutId)).blockingAwait();
    }

    // ---- Routines ----
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    Completable putRoutine(Routine routine);

    default Completable saveRoutine(Routine routine) {
        routine.updatedAt = System.currentTimeMillis();
        routine.pendingSync = true;
        return clearDeletion(SyncDeletion.ROUTINES, routine.id).andThen(putRoutine(routine));
    }

    @Query("DELETE FROM routines WHERE id = :id")
    Completable removeRoutine(String id);

    default Completable deleteRoutine(String id) {
        return logDeletion(SyncDeletion.ROUTINES, id).andThen(removeRoutine(id));
    }

    @Query("UPDATE routines SET pendingSync = 0 WHERE id = :id AND updatedAt = :updatedAt")
    Completable markRoutineUploaded(String id, long updatedAt);

    @Query("SELECT * FROM routines")
    Single<List<Routine>> getEveryRoutineSync();

    @Query("SELECT * FROM routines WHERE personId = :personId ORDER BY createdAt, name")
    LiveData<List<Routine>> observeRoutines(String personId);

    @Query("SELECT * FROM routines WHERE personId = :personId ORDER BY createdAt, name")
    Single<List<Routine>> getRoutinesSync(String personId);

    @Query("SELECT * FROM routines WHERE id = :id")
    Maybe<Routine> getRoutine(String id);

    // ---- Your own exercises ----
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    Completable putExercise(CustomExercise exercise);

    default Completable saveExercise(CustomExercise exercise) {
        exercise.updatedAt = System.currentTimeMillis();
        exercise.pendingSync = true;
        return clearDeletion(SyncDeletion.EXERCISES, exercise.id).andThen(putExercise(exercise));
    }

    @Query("DELETE FROM exercises WHERE id = :id")
    Completable removeExercise(String id);

    @Query("UPDATE exercises SET pendingSync = 0 WHERE id = :id AND updatedAt = :updatedAt")
    Completable markExerciseUploaded(String id, long updatedAt);

    @Query("SELECT * FROM exercises ORDER BY name")
    Single<List<CustomExercise>> getExercisesSync();

    @Query("SELECT * FROM exercises ORDER BY name")
    LiveData<List<CustomExercise>> observeExercises();

    /** Removes everything Fitness for a person (they were removed in Settings › Family). */
    @Transaction
    default void deleteEverythingOfBlocking(String personId) {
        for (Workout w : getWorkoutsSync(personId).blockingGet()) deleteWorkoutBlocking(w.id);
        for (Routine r : getRoutinesSync(personId).blockingGet()) deleteRoutine(r.id).blockingAwait();
    }
}
