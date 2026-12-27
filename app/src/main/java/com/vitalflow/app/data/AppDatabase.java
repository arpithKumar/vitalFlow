package com.vitalflow.app.data;

import com.vitalflow.app.data.people.Person;
import androidx.room.Database;
import androidx.room.RoomDatabase;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.SyncDeletion;
import com.vitalflow.app.data.entity.Vital;

@Database(entities = {Vital.class, Medication.class, DailyHealth.class, PeriodLog.class, FoodLog.class, MedicationHistory.class, SyncDeletion.class, Person.class,
        com.vitalflow.app.data.fitness.Workout.class, com.vitalflow.app.data.fitness.WorkoutSet.class,
        com.vitalflow.app.data.fitness.Routine.class, com.vitalflow.app.data.fitness.CustomExercise.class}, version = 17)
public abstract class AppDatabase extends RoomDatabase {
    public abstract AppDao appDao();

    public abstract com.vitalflow.app.data.fitness.FitnessDao fitnessDao();
}