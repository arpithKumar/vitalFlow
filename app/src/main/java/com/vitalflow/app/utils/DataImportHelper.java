package com.vitalflow.app.utils;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.Uri;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.repair.StoredDateRepairJob;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.PeriodLog;

import com.vitalflow.app.utils.xlsx.XlsxReader;

import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class DataImportHelper {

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
        List<Medication> restoredMeds    = new ArrayList<>();
        List<PeriodLog>  restoredPeriods = new ArrayList<>();

        // ---- Medications sheet ----
        List<List<String>> sheetMeds = workbook.get("Medications");
        if (sheetMeds != null) {
            for (int i = 1; i < sheetMeds.size(); i++) {
                List<String> row = sheetMeds.get(i);
                if (row.isEmpty()) continue;
                try {
                    String name = cell(row, 0);
                    if (name.isEmpty()) continue;

                    String dosage        = cell(row, 1);
                    String type          = cell(row, 2);
                    if (type.isEmpty()) type = "Pill";
                    String time          = cell(row, 3);

                    String freqStr = cell(row, 4).replaceAll("[^0-9]", "");
                    int frequency  = freqStr.isEmpty() ? 1 : Integer.parseInt(freqStr);

                    String scheduledDays = cell(row, 5);
                    String startDate     = cell(row, 6);
                    if (startDate.isEmpty()) {
                        startDate = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
                                .format(new Date());
                    }
                    String endDate = cell(row, 7);
                    if (endDate.isEmpty()) endDate = "Forever";

                    String doctor   = cell(row, 8);
                    String hospital = cell(row, 9);

                    String pillsStr = cell(row, 10).replaceAll("[^0-9]", "");
                    int pillsLeft   = pillsStr.isEmpty() ? 30 : Integer.parseInt(pillsStr);

                    String takenStr = cell(row, 11).replaceAll("[^0-9]", "");
                    int takenToday  = takenStr.isEmpty() ? 0 : Integer.parseInt(takenStr);

                    String status        = cell(row, 12);
                    if (status.isEmpty()) status = "PENDING";
                    String lastActionDate = cell(row, 13);
                    String rxUri         = cell(row, 14);
                    // Added in version 12; older files leave them empty and the stored-data repair fills dose times.
                    List<Integer> doseTimes = DoseSchedule.fromText(cell(row, 15));
                    Recurrence repeat = Recurrence.parse(cell(row, 16));

                    Medication med = new Medication(
                            name, dosage, type, time,
                            doctor, hospital, startDate, endDate,
                            pillsLeft, frequency, scheduledDays, rxUri);
                    med.setTimesTakenToday(takenToday);
                    med.setDbStatus(status);
                    med.setLastActionDate(lastActionDate);
                    if (!doseTimes.isEmpty()) med.setDoseTimes(DoseSchedule.format(doseTimes));
                    if (repeat != null) med.setRepeatRule(repeat.format());

                    restoredMeds.add(med);
                } catch (Exception ignored) {
                    // Skip corrupted rows silently
                }
            }
        }

        // ---- Cycle History sheet ----
        List<List<String>> sheetCycle = workbook.get("Cycle History");
        if (sheetCycle != null) {
            for (int i = 1; i < sheetCycle.size(); i++) {
                List<String> row = sheetCycle.get(i);
                if (row.isEmpty()) continue;
                try {
                    String date = cell(row, 0);
                    if (date.isEmpty()) continue;

                    boolean isFlow = cell(row, 1).equalsIgnoreCase("Yes");

                    String intensityStr = cell(row, 2);
                    int intensity = 0;
                    if (intensityStr.equalsIgnoreCase("Light"))  intensity = 1;
                    else if (intensityStr.equalsIgnoreCase("Medium")) intensity = 2;
                    else if (intensityStr.equalsIgnoreCase("Heavy"))  intensity = 3;

                    String symptoms = cell(row, 3);
                    restoredPeriods.add(new PeriodLog(date, isFlow, intensity, symptoms));
                } catch (Exception ignored) {
                    // Skip corrupted rows silently
                }
            }
        }

        // ---- Persist to Room (blocking is fine — we're on Schedulers.io()) ----
        int total = 0;
        for (Medication m : restoredMeds) {
            appDao.insertMedication(m).blockingSubscribe();
            total++;
        }
        for (PeriodLog p : restoredPeriods) {
            appDao.insertPeriodLog(p).blockingSubscribe();
            total++;
        }

        if (total == 0) {
            throw new ImportProblem("No valid data found to restore. Check the Excel file format.");
        }
        return total;
    }

    /** The cell's text, or "" if the row is shorter. */
    private static String cell(List<String> row, int column) {
        return column < row.size() ? row.get(column) : "";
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
