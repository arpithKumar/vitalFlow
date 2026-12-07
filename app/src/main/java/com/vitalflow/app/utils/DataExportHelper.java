package com.vitalflow.app.utils;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Vital;

import com.vitalflow.app.utils.xlsx.XlsxWriter;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class DataExportHelper {

    // Fire and forget: the export should finish and share even if the user leaves the screen.
    @SuppressLint("CheckResult")
    public static void exportData(Context context, AppDao appDao) {
        Toast.makeText(context, "Generating Excel Report...", Toast.LENGTH_SHORT).show();

        // Builds and writes the file on an IO thread; the share sheet opens on the main thread.
        Single.fromCallable(() -> writeReport(context, appDao))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        file -> shareFile(context, file),
                        e -> {
                            AppLog.error("Export", "Export failed", e);
                            Toast.makeText(context, "Export Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        });
    }

    private static File writeReport(Context context, AppDao appDao) throws IOException {
        List<Medication> meds = appDao.getAllMedicationsSync().blockingGet();
        List<Vital> vitals = appDao.getAllVitalsSync().blockingGet();
        List<DailyHealth> daily = appDao.getAllDailyHealthSync().blockingGet();
        List<PeriodLog> cycles = appDao.getAllLogsSync().blockingGet();
        List<FoodLog> food = appDao.getAllFoodLogsSync().blockingGet();

        XlsxWriter workbook = new XlsxWriter();

        // Sheet and column names are read back by DataImportHelper: keep them as they are.
        XlsxWriter.Sheet sheetMeds = workbook.sheet("Medications").row(
                "Name", "Dosage", "Type", "Time", "Frequency/Day",
                "Scheduled Days", "Start Date", "End Date", "Doctor Name",
                "Hospital Name", "Pills Left", "Times Taken Today", "Status",
                "Last Action Date", "Prescription URI (Rx)", "Dose Times", "Repeats");
        for (Medication m : meds) {
            sheetMeds.row(
                    m.getName(),
                    m.getDosage(),
                    m.getType() != null ? m.getType() : "Pill",
                    m.getTime(),
                    m.getFrequencyPerDay(),
                    m.getSelectedDays(),
                    m.getStartDate(),
                    m.getEndDate(),
                    m.getDoctorName() != null ? m.getDoctorName() : "",
                    m.getHospitalName() != null ? m.getHospitalName() : "",
                    m.getPillsLeft(),
                    m.getTimesTakenToday(),
                    m.getDbStatus() != null ? m.getDbStatus() : "PENDING",
                    m.getLastActionDate() != null ? m.getLastActionDate() : "",
                    m.getPrescriptionUri() != null ? m.getPrescriptionUri() : "",
                    DoseSchedule.toText(DoseSchedule.forMedication(m.getDoseTimes(), m.getTime(), m.getFrequencyPerDay())),
                    m.getRepeatRule() != null ? m.getRepeatRule() : "");
        }

        XlsxWriter.Sheet sheetVitals = workbook.sheet("Vitals").row("Date", "Type", "Value", "Unit", "Context/Notes");
        for (Vital v : vitals) {
            sheetVitals.row(
                    v.getDate(),
                    v.getType(),
                    v.getValue1() + (v.getValue2() != null ? "/" + v.getValue2() : ""),
                    v.getUnit(),
                    v.getContextTags() + " " + v.getSymptoms());
        }

        XlsxWriter.Sheet sheetDaily = workbook.sheet("Daily Stats").row("Date", "Steps", "Water (ml)", "Sleep", "Mood (1-5)");
        for (DailyHealth d : daily) {
            sheetDaily.row(d.getDate(), d.getStepCount(), d.getWaterIntakeMl(), d.getSleepDuration(),
                    getMoodString(d.getMoodRating()));
        }

        XlsxWriter.Sheet sheetCycle = workbook.sheet("Cycle History").row("Date", "Flow?", "Intensity", "Symptoms");
        for (PeriodLog p : cycles) {
            sheetCycle.row(p.date, p.isFlow ? "Yes" : "No", getIntensityString(p.flowIntensity), p.symptoms);
        }

        XlsxWriter.Sheet sheetFood = workbook.sheet("Nutrition").row("Date", "Time", "Food", "Calories", "Macros");
        for (FoodLog f : food) {
            sheetFood.row(f.date, f.time, f.foodName, f.calories, f.macros);
        }

        String fileName = "VitalFlow_Report_" + new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()) + ".xlsx";
        File file = FileShareUtils.exportFile(context, fileName);
        try (FileOutputStream out = new FileOutputStream(file)) {
            workbook.write(out);
        }
        return file;
    }

    private static String getIntensityString(int intensity) {
        if (intensity == 1) return "Light";
        if (intensity == 2) return "Medium";
        if (intensity == 3) return "Heavy";
        return "-";
    }

    private static String getMoodString(int rating) {
        return switch (rating) {
            case 1 -> "Terrible 😭";
            case 2 -> "Bad 😞";
            case 3 -> "Neutral 😐";
            case 4 -> "Good 🙂";
            case 5 -> "Excellent 🤩";
            default -> "Not Logged";
        };
    }

    private static void shareFile(Context context, File file) {
        try {
            Uri contentUri = FileShareUtils.uriFor(context, file);
            Intent intent = new Intent(Intent.ACTION_SEND);

            // MIME type for .xlsx
            intent.setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

            intent.putExtra(Intent.EXTRA_SUBJECT, "My Health Report (VitalFlow)");
            intent.putExtra(Intent.EXTRA_STREAM, contentUri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            Intent chooser = Intent.createChooser(intent, "Share Report");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);

        } catch (Exception e) {
            AppLog.error("Export", "Export not shared", e);
        }
    }
}