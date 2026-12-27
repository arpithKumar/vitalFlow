package com.vitalflow.app.utils;

import com.vitalflow.app.data.people.Person;
import android.annotation.SuppressLint;
import android.content.Context;
import android.net.Uri;

import com.vitalflow.app.R;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.repair.StoredDateRepairJob;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Vital;

import com.vitalflow.app.utils.xlsx.XlsxReader;

import java.io.InputStream;
import java.util.List;
import java.util.Map;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class DataImportHelper {

    /** What to tell the person after a restore that worked. */
    public static String doneMessage(Context context, int itemsRestored) {
        return itemsRestored == 0 ? context.getString(R.string.restore_nothing_new)
                : context.getResources().getQuantityString(R.plurals.settings_restore_done,
                itemsRestored, itemsRestored);
    }

    public interface ImportCallback {
        void onSuccess(int itemsRestored);
        void onError(String error);
    }

    /**
     * Parses {@code excelUri} on an IO thread and inserts the restored records into Room.
     * Delivers the result on the main thread via {@code callback}.
     * No raw threads — uses RxJava {@code Single.fromCallable}.
     */
    // Not tied to the screen on purpose: a restore that stopped halfway would leave part of the
    // data restored, so it always runs to the end, even if Settings is closed.
    @SuppressLint("CheckResult")
    public static void restoreFromExcel(Context context, Uri excelUri, AppDao appDao,
                                        StoredDateRepairJob dateRepair, ImportCallback callback) {
        Single.fromCallable(() -> {
                    int restored = doImport(context, excelUri, appDao);
                    // Files exported by older versions hold dates in the phone's language.
                    dateRepair.run();
                    return restored;
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        callback::onSuccess,
                        error -> {
                            AppLog.error("Import", "Restore from Excel failed", error);
                            // Our own messages explain the problem; anything else is not shown as raw text.
                            callback.onError(error instanceof ImportProblem && error.getMessage() != null
                                    ? error.getMessage()
                                    : "The file couldn't be restored. Check that it is a VitalFlow export.");
                        }
                );
    }

    // -----------------------------------------------------------------------
    // Private — runs entirely on Schedulers.io()
    // -----------------------------------------------------------------------

    /** Returns the total number of records restored, or throws on failure. */
    private static int doImport(Context context, Uri excelUri, AppDao appDao) throws Exception {
        Map<String, List<List<String>>> workbook;
        try (InputStream inputStream = context.getContentResolver().openInputStream(excelUri)) {
            if (inputStream == null) {
                throw new ImportProblem("Could not open the file. It might be inaccessible or deleted.");
            }
            workbook = XlsxReader.read(inputStream);
        } catch (java.io.IOException e) {
            throw new ImportProblem("This file can't be read. Choose a VitalFlow Excel export (.xlsx).", e);
        }
        ExcelBackup.Data file = ExcelBackup.read(workbook);
        if (file.recordCount() == 0 && file.waterGoalMl == null && file.sleepGoalHours == null) {
            throw new ImportProblem("No valid data found to restore. Check the Excel file format.");
        }

        ExcelBackup.Data phone = new ExcelBackup.Data();
        phone.meds.addAll(appDao.getAllMedicationsSync().blockingGet());
        phone.vitals.addAll(appDao.getAllVitalsSync().blockingGet());
        phone.days.addAll(appDao.getAllDailyHealthSync(Person.YOU).blockingGet());
        phone.periods.addAll(appDao.getAllLogsSync(Person.YOU).blockingGet());
        phone.food.addAll(appDao.getAllFoodLogsSync().blockingGet());
        phone.history.addAll(appDao.getEveryMedicationHistorySync().blockingGet());
        com.vitalflow.app.data.fitness.FitnessDao fitness = dagger.hilt.android.EntryPointAccessors
                .fromApplication(context.getApplicationContext(), com.vitalflow.app.widget.WidgetEntryPoint.class).getFitnessDao();
        phone.workouts.addAll(fitness.getWorkoutsSync(Person.YOU).blockingGet());
        phone.sets.addAll(fitness.getAllSetsSync(Person.YOU).blockingGet());
        phone.routines.addAll(fitness.getRoutinesSync(Person.YOU).blockingGet());
        phone.exercises.addAll(fitness.getExercisesSync().blockingGet());
        ExcelBackup.Data plan = RestorePlan.of(file, phone);

        // ---- Persist to Room (blocking is fine: this runs on Schedulers.io()) ----
        // Each insert marks the record for the next cloud backup too.
        for (Medication m : plan.meds) appDao.insertMedication(m).blockingAwait();
        for (Vital v : plan.vitals) appDao.insertVital(v).blockingAwait();
        for (DailyHealth d : plan.days) appDao.insertDailyHealth(d).blockingAwait();
        for (PeriodLog p : plan.periods) appDao.insertPeriodLog(p).blockingAwait();
        for (FoodLog f : plan.food) appDao.insertFoodLog(f).blockingAwait();
        for (MedicationHistory h : plan.history) {
            h.id = 0; // a new row here; the file's order is kept by the timestamp
            appDao.insertMedicationHistory(h).blockingAwait();
        }
        for (com.vitalflow.app.data.fitness.Workout w : plan.workouts) fitness.saveWorkout(w).blockingAwait();
        for (com.vitalflow.app.data.fitness.WorkoutSet set : plan.sets) fitness.saveSet(set).blockingAwait();
        for (com.vitalflow.app.data.fitness.Routine r : plan.routines) fitness.saveRoutine(r).blockingAwait();
        for (com.vitalflow.app.data.fitness.CustomExercise e : plan.exercises) fitness.saveExercise(e).blockingAwait();
        if (plan.waterGoalMl != null && plan.waterGoalMl > 0) Goals.setWater(context, plan.waterGoalMl);
        if (plan.sleepGoalHours != null && plan.sleepGoalHours > 0) {
            context.getSharedPreferences("vital_prefs", Context.MODE_PRIVATE).edit()
                    .putFloat("sleep_goal_hours", plan.sleepGoalHours).apply();
        }
        return plan.recordCount();
    }

    /** A problem with the chosen file, worded for the user. */
    static final class ImportProblem extends Exception {
        ImportProblem(String message) {
            super(message);
        }

        ImportProblem(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
