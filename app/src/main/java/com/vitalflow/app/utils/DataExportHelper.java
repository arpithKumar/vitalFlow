package com.vitalflow.app.utils;

import com.vitalflow.app.data.people.Person;
import com.vitalflow.app.R;

import androidx.core.content.ContextCompat;

import androidx.annotation.ColorRes;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.vitalflow.app.data.dao.AppDao;

import com.vitalflow.app.utils.xlsx.XlsxWriter;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class DataExportHelper {

    /** Settings key of the sleep goal in hours (a float), as set on onboarding and Home. */
    private static final String SLEEP_GOAL = "sleep_goal_hours";

    // Fire and forget: the export should finish and share even if the user leaves the screen.
    @SuppressLint("CheckResult")
    public static void exportData(Context context, AppDao appDao) {
        Toast.makeText(context, R.string.export_making, Toast.LENGTH_SHORT).show();

        // Builds and writes the file on an IO thread; the share sheet opens on the main thread.
        Single.fromCallable(() -> writeReport(context, appDao))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        uri -> {
                            if (ExportDelivery.deliver(context, uri, ExportDelivery.Kind.EXCEL)) {
                                Toast.makeText(context, R.string.export_saved, Toast.LENGTH_SHORT).show();
                            }
                        },
                        e -> {
                            AppLog.error("Export", "Export failed", e);
                            Toast.makeText(context, R.string.export_failed, Toast.LENGTH_SHORT).show();
                        });
    }

    private static Uri writeReport(Context context, AppDao appDao) throws IOException {
        ExcelBackup.Data data = new ExcelBackup.Data();
        data.meds.addAll(appDao.getMedicationsSync(Person.YOU).blockingGet());
        data.vitals.addAll(appDao.getVitalsSync(Person.YOU).blockingGet());
        data.days.addAll(appDao.getAllDailyHealthSync(Person.YOU).blockingGet());
        data.periods.addAll(appDao.getAllLogsSync(Person.YOU).blockingGet());
        data.food.addAll(appDao.getAllFoodLogsSync().blockingGet());
        data.history.addAll(appDao.getEveryMedicationHistorySync(Person.YOU).blockingGet());
        com.vitalflow.app.data.fitness.FitnessDao fitness = dagger.hilt.android.EntryPointAccessors
                .fromApplication(context.getApplicationContext(), com.vitalflow.app.widget.WidgetEntryPoint.class).getFitnessDao();
        for (com.vitalflow.app.data.fitness.Workout w : fitness.getWorkoutsSync(Person.YOU).blockingGet()) {
            if (!w.isGoing()) data.workouts.add(w); // a workout still going is saved once it's finished
        }
        data.sets.addAll(fitness.getAllSetsSync(Person.YOU).blockingGet());
        data.routines.addAll(fitness.getRoutinesSync(Person.YOU).blockingGet());
        data.exercises.addAll(fitness.getExercisesSync().blockingGet());
        data.waterGoalMl = Goals.water(context);
        android.content.SharedPreferences prefs = context.getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        if (prefs.contains(SLEEP_GOAL)) data.sleepGoalHours = prefs.getFloat(SLEEP_GOAL, 8f);

        // Lumen look: a soft header row with a hairline, each sheet's tab in its area's colour.
        Context light = PrintColors.light(context);
        XlsxWriter workbook = new XlsxWriter().look(argb(light, R.color.lumen_paper_alt),
                argb(light, R.color.lumen_ink), argb(light, R.color.lumen_hairline));
        ExcelBackup.write(data, workbook, new ExcelBackup.Look() {
            @Override
            public int tab(String sheet) {
                return argb(light, switch (sheet) {
                    case ExcelBackup.MEDICATIONS, ExcelBackup.DOSE_HISTORY -> R.color.lumen_hue_violet;
                    case ExcelBackup.VITALS -> R.color.lumen_hue_rose;
                    case ExcelBackup.CYCLE -> R.color.lumen_hue_magenta;
                    case ExcelBackup.NUTRITION, ExcelBackup.WORKOUTS, ExcelBackup.SETS, ExcelBackup.ROUTINES,
                         ExcelBackup.EXERCISES -> R.color.lumen_hue_green;
                    default -> R.color.lumen_hue_blue;
                });
            }

            @Override
            public String mood(int rating) {
                return moodName(light, rating);
            }
        });

        String fileName = "VitalFlow_Report_" + new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()) + ".xlsx";
        // Into Downloads from Android 10; before that into the app's exports folder, to be shared.
        if (Downloads.isAvailable()) {
            return Downloads.save(context, fileName, ExportDelivery.Kind.EXCEL.mime, workbook::write);
        }
        File file = FileShareUtils.exportFile(context, fileName);
        try (FileOutputStream out = new FileOutputStream(file)) {
            workbook.write(out);
        }
        return FileShareUtils.uriFor(context, file);
    }

    /** The mood as on Home ("Good"), with its number; nothing when none was logged. */
    private static String moodName(Context context, int rating) {
        int name = switch (rating) {
            case 1 -> R.string.home_mood_1;
            case 2 -> R.string.home_mood_2;
            case 3 -> R.string.home_mood_3;
            case 4 -> R.string.home_mood_4;
            case 5 -> R.string.home_mood_5;
            default -> 0;
        };
        return name == 0 ? "" : context.getString(R.string.export_mood, context.getString(name), rating);
    }

    private static int argb(Context context, @ColorRes int colour) {
        return ContextCompat.getColor(context, colour);
    }
}