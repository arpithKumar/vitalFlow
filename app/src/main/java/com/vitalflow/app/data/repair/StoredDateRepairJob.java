package com.vitalflow.app.data.repair;

import com.vitalflow.app.data.people.PersonKeys;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Vital;

import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

/**
 * Rewrites dates and times saved by older versions in the phone's language into the fixed formats of
 * {@link com.vitalflow.app.utils.DateKeys}, and fills in each medication's dose times (version 11). Safe to run any number of times: values already in the
 * right format are left alone. Runs at app start, and after data comes back from the cloud backup or
 * an Excel file, which may hold values written by an older version.
 */
@Singleton
public class StoredDateRepairJob {

    private static final String TAG = "StoredDateRepair";

    private final Context context;
    private final AppDao dao;

    @Inject
    public StoredDateRepairJob(@ApplicationContext Context context, AppDao dao) {
        this.context = context;
        this.dao = dao;
    }

    @WorkerThread
    public synchronized void run() {
        Locale phone = Locale.getDefault();
        int fixed = 0;

        for (Medication m : dao.getAllMedicationsSync().blockingGet()) {
            boolean changed = false;
            String start = repaired(m.getStartDate(), s -> StoredDateRepair.medDate(s, phone));
            if (start != null) { m.setStartDate(start); changed = true; }
            String end = repaired(m.getEndDate(), s -> StoredDateRepair.medDate(s, phone));
            if (end != null) { m.setEndDate(end); changed = true; }
            String time = repaired(m.getTime(), StoredDateRepair::doseTime);
            if (time != null) { m.setTime(time); changed = true; }
            String lastAction = repaired(m.getLastActionDate(), StoredDateRepair::dayKey);
            if (lastAction != null) { m.setLastActionDate(lastAction); changed = true; }
            String doses = StoredDateRepair.doseTimes(m.getDoseTimes(), m.getTime(), m.getFrequencyPerDay());
            if (!doses.equals(m.getDoseTimes())) { m.setDoseTimes(doses); changed = true; }
            if (changed) { dao.insertMedication(m).blockingAwait(); fixed++; }
        }

        for (Vital v : dao.getAllVitalsSync().blockingGet()) {
            String date = repaired(v.getDate(), StoredDateRepair::timestamp);
            if (date != null) { v.setDate(date); dao.insertVital(v).blockingAwait(); fixed++; }
        }

        for (FoodLog f : dao.getAllFoodLogsSync().blockingGet()) {
            String date = repaired(f.date, StoredDateRepair::dayKey);
            String time = repaired(f.time, StoredDateRepair::clock);
            if (date != null) f.date = date;
            if (time != null) f.time = time;
            if (date != null || time != null) { dao.updateFoodLog(f).blockingAwait(); fixed++; }
        }

        // Daily stats and cycle logs are keyed by the date, so a repaired row moves to the new key. If a
        // row already exists under the right key, that one is kept and the old-format copy dropped.
        Set<String> dailyKeys = new HashSet<>();
        for (DailyHealth d : dao.getAllDailyHealthSync().blockingGet()) {
            dailyKeys.add(PersonKeys.docId(d.getPersonId(), d.getDate()));
        }
        for (DailyHealth d : dao.getAllDailyHealthSync().blockingGet()) {
            String old = d.getDate();
            String key = repaired(old, StoredDateRepair::dayKey);
            if (key == null) continue;
            if (dailyKeys.add(PersonKeys.docId(d.getPersonId(), key))) {
                d.setDate(key);
                dao.insertDailyHealth(d).blockingAwait();
            }
            dao.deleteDailyHealth(d.getPersonId(), old).blockingAwait();
            fixed++;
        }

        Set<String> cycleKeys = new HashSet<>();
        for (PeriodLog p : dao.getEveryPeriodLogSync().blockingGet()) cycleKeys.add(PersonKeys.docId(p.personId, p.date));
        for (PeriodLog p : dao.getEveryPeriodLogSync().blockingGet()) {
            String old = p.date;
            String key = repaired(old, StoredDateRepair::dayKey);
            if (key == null) continue;
            if (cycleKeys.add(PersonKeys.docId(p.personId, key))) {
                p.date = key;
                dao.insertPeriodLog(p).blockingAwait();
            }
            dao.deletePeriodLog(p.personId, old).blockingAwait();
            fixed++;
        }

        fixed += repairPrefs("vital_prefs", "last_streak_date", "daily_tip_date");
        fixed += repairPrefs("step_prefs", "date");
        if (fixed > 0) Log.i(TAG, "Repaired " + fixed + " stored dates");
    }

    /** The repaired value when it differs from what is stored; null when nothing needs to change. */
    @Nullable
    private static String repaired(@Nullable String stored, UnaryOperator<String> repair) {
        if (stored == null) return null;
        String value = repair.apply(stored);
        return value == null || Objects.equals(value, stored) ? null : value;
    }

    private int repairPrefs(String file, String... keys) {
        SharedPreferences prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        int fixed = 0;
        for (String key : keys) {
            String value = repaired(prefs.getString(key, null), StoredDateRepair::dayKey);
            if (value != null) { editor.putString(key, value); fixed++; }
        }
        if (fixed > 0) editor.apply();
        return fixed;
    }
}
