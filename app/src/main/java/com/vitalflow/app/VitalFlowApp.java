package com.vitalflow.app;

import android.annotation.SuppressLint;
import android.app.Application;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.appcompat.app.AppCompatDelegate;

import com.vitalflow.app.data.repair.StoredDateRepairJob;
import com.vitalflow.app.diagnostics.CrashReporting;

import javax.inject.Inject;

import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.schedulers.Schedulers;

import dagger.hilt.android.HiltAndroidApp;

@HiltAndroidApp
public class VitalFlowApp extends Application {

    @Inject
    CrashReporting crashReporting;

    @Inject
    StoredDateRepairJob dateRepair;

    // The start-up date repair is fire and forget for the life of the process; nothing ever cancels it.
    @SuppressLint("CheckResult")
    @Override
    public void onCreate() {
        super.onCreate();
        // Match the crash-reporting service to the user's saved opt-in (off by default).
        crashReporting.applySavedChoice();

        // Apply theme before any Activity creates its window to prevent cold-start flash
        SharedPreferences prefs = getSharedPreferences("theme_prefs", MODE_PRIVATE);
        AppCompatDelegate.setDefaultNightMode(
                prefs.getBoolean("is_dark_mode", false)
                        ? AppCompatDelegate.MODE_NIGHT_YES
                        : AppCompatDelegate.MODE_NIGHT_NO);

        // OLED true-black: set window background to black before Activity inflates
        if (prefs.getBoolean("oled_mode", false) && prefs.getBoolean("is_dark_mode", false)) {
            setTheme(R.style.Theme_VitalFlow_OLED);
        }

        // Bluetooth pairing was removed; forget the last paired device older versions saved.
        deleteSharedPreferences("ble_prefs");

        // Dates saved by older versions in the phone's language are rewritten in the fixed format.
        // Fire and forget: it runs once per start, and screens cope with an unrepaired value meanwhile.
        Completable.fromAction(dateRepair::run)
                .subscribeOn(Schedulers.io())
                .subscribe(() -> { }, e -> Log.e("VitalFlowApp", "Stored date repair failed", e));
    }
}
