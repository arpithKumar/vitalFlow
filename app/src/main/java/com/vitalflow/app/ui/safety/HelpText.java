package com.vitalflow.app.ui.safety;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.location.LocationManagerCompat;

import com.vitalflow.app.R;
import com.vitalflow.app.utils.AppLog;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * "Text Mum my location" on the emergency card: opens the phone's messaging app with "I need help.
 * My location: <map link>" to that number. The person presses Send; VitalFlow never sends anything.
 * Location permission is asked the first time only, and the location is read only now, once. If it
 * can't be found in a few seconds, the message opens without it.
 */
public final class HelpText {

    private static final String TAG = "HelpText";
    private static final long WAIT_MS = 6000;
    private static final AtomicInteger KEYS = new AtomicInteger();

    private HelpText() {
    }

    public static void send(Context context, String phone) {
        ComponentActivity activity = activityOf(context);
        if (hasLocationPermission(context) || activity == null) {
            locateThenOpen(context, phone);
            return;
        }
        // Asked from a card inside a list or a sheet: a one-time request through the activity.
        AtomicBoolean asked = new AtomicBoolean();
        String key = "help_text_location_" + KEYS.incrementAndGet();
        AtomicReference<ActivityResultLauncher<String[]>> launcher = new AtomicReference<>();
        launcher.set(activity.getActivityResultRegistry().register(key,
                new ActivityResultContracts.RequestMultiplePermissions(), (Map<String, Boolean> granted) -> {
                    if (asked.getAndSet(true)) return;
                    launcher.get().unregister();
                    locateThenOpen(activity, phone);
                }));
        launcher.get().launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
    }

    private static void locateThenOpen(Context context, String phone) {
        LocationManager lm = ContextCompat.getSystemService(context, LocationManager.class);
        String provider = lm == null ? null : provider(lm);
        if (!hasLocationPermission(context) || provider == null) {
            open(context, phone, null);
            return;
        }
        Toast.makeText(context, R.string.emergency_text_finding, Toast.LENGTH_SHORT).show();
        AtomicBoolean done = new AtomicBoolean();
        CancellationSignal cancel = new CancellationSignal();
        Handler main = new Handler(Looper.getMainLooper());
        Runnable giveUp = () -> {
            if (done.getAndSet(true)) return;
            cancel.cancel();
            Location last = lastKnown(lm);
            if (last == null) Toast.makeText(context, R.string.emergency_text_no_location, Toast.LENGTH_LONG).show();
            open(context, phone, last);
        };
        main.postDelayed(giveUp, WAIT_MS);
        try {
            LocationManagerCompat.getCurrentLocation(lm, provider, cancel, ContextCompat.getMainExecutor(context), location -> {
                if (done.getAndSet(true)) return;
                main.removeCallbacks(giveUp);
                Location found = location != null ? location : lastKnown(lm);
                if (found == null) Toast.makeText(context, R.string.emergency_text_no_location, Toast.LENGTH_LONG).show();
                open(context, phone, found);
            });
        } catch (SecurityException | IllegalArgumentException e) {
            AppLog.warn(TAG, "Location not available", e);
            main.removeCallbacks(giveUp);
            if (!done.getAndSet(true)) open(context, phone, null);
        }
    }

    private static void open(Context context, String phone, @Nullable Location location) {
        String body = location == null ? context.getString(R.string.emergency_text_message)
                : context.getString(R.string.emergency_text_message_location,
                MedicalIdText.mapsLink(location.getLatitude(), location.getLongitude()));
        Intent intent = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + phone.replaceAll("[^0-9+]", "")))
                .putExtra("sms_body", body)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, R.string.emergency_no_sms_app, Toast.LENGTH_LONG).show();
        }
    }

    @Nullable
    private static String provider(LocationManager lm) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LocationManagerCompat.hasProvider(lm, LocationManager.FUSED_PROVIDER)
                && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
            return LocationManager.FUSED_PROVIDER;
        }
        if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return LocationManager.NETWORK_PROVIDER;
        if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) return LocationManager.GPS_PROVIDER;
        return null;
    }

    @Nullable
    private static Location lastKnown(LocationManager lm) {
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException e) {
            return null;
        }
        return best;
    }

    private static boolean hasLocationPermission(Context c) {
        return ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @Nullable
    private static ComponentActivity activityOf(Context c) {
        while (c instanceof ContextWrapper) {
            if (c instanceof ComponentActivity a) return a;
            c = ((ContextWrapper) c).getBaseContext();
        }
        return null;
    }
}
