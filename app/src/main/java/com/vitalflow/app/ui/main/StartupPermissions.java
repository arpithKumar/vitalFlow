package com.vitalflow.app.ui.main;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.vitalflow.app.ui.custom.PermissionBottomSheet;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Asks for activity recognition (step counting) and notifications. The first launch explains why
 * in a sheet; later launches ask again only for what is still askable, and a permission that was
 * denied is never asked for again (some phones would otherwise ask on every start).
 * Create it as a field of the activity: its result launcher must be registered before onCreate ends.
 */
public final class StartupPermissions {

    private static final String PREFS = "perm_prefs";
    private static final String KEY_ASKED = "permissions_requested";
    private static final String KEY_DENIED_PREFIX = "perm_denied_";

    private final AppCompatActivity activity;
    private final ActivityResultLauncher<String[]> launcher;

    public StartupPermissions(AppCompatActivity activity) {
        this.activity = activity;
        this.launcher = activity.registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(), this::remember);
    }

    /** Asks for what is missing and still askable. Call on a fresh start, not after a rotation. */
    public void request() {
        SharedPreferences prefs = prefs();
        boolean firstAsk = !prefs.getBoolean(KEY_ASKED, false);
        List<String> wanted = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            addIfAskable(wanted, Manifest.permission.ACTIVITY_RECOGNITION, firstAsk);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            addIfAskable(wanted, Manifest.permission.POST_NOTIFICATIONS, firstAsk);
        }
        if (wanted.isEmpty()) return;
        prefs.edit().putBoolean(KEY_ASKED, true).apply();
        String[] permissions = wanted.toArray(new String[0]);
        if (firstAsk) {
            PermissionBottomSheet sheet = new PermissionBottomSheet();
            sheet.setOnAllowClicked(() -> launcher.launch(permissions));
            sheet.show(activity.getSupportFragmentManager(), "PermissionSheet");
        } else {
            launcher.launch(permissions);
        }
    }

    /** Not granted, not denied before, and either the first ask or the system still allows asking. */
    private void addIfAskable(List<String> list, String permission, boolean firstAsk) {
        if (ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED) return;
        if (prefs().getBoolean(KEY_DENIED_PREFIX + permission, false)) return;
        if (firstAsk || ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)) {
            list.add(permission);
        }
    }

    private void remember(Map<String, Boolean> result) {
        SharedPreferences.Editor editor = prefs().edit();
        for (Map.Entry<String, Boolean> entry : result.entrySet()) {
            if (!entry.getValue()) editor.putBoolean(KEY_DENIED_PREFIX + entry.getKey(), true);
        }
        editor.apply();
    }

    private SharedPreferences prefs() {
        return activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
