package com.vitalflow.app.ui.main;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.vitalflow.app.R;
import com.vitalflow.app.utils.ConnectionNotice;

/**
 * The small status pill under the status bar. It shows for a few seconds when the connection
 * drops, when the user asks for something that needs the internet while offline
 * ({@link ConnectionNotice}), and "Back online" when the connection returns; otherwise it is hidden.
 */
public final class ConnectionStatusBar implements DefaultLifecycleObserver {

    private static final long OFFLINE_NOTICE_MS = 3000;
    private static final long ONLINE_NOTICE_MS = 2000;

    private final AppCompatActivity activity;
    private final TextView pill;
    private final ConnectivityManager connectivity;
    private final ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onAvailable(@NonNull Network network) {
            activity.runOnUiThread(ConnectionStatusBar.this::onConnectionBack);
        }

        @Override
        public void onLost(@NonNull Network network) {
            activity.runOnUiThread(ConnectionStatusBar.this::onConnectionLost);
        }
    };
    /** True from losing the connection until it is back, so "Back online" only follows a real outage. */
    private boolean offline;
    private boolean destroyed;

    private final Runnable hide = new Runnable() {
        @Override
        public void run() {
            if (destroyed) return;
            pill.animate().alpha(0f).setDuration(250)
                    .withEndAction(() -> pill.setVisibility(View.GONE))
                    .start();
        }
    };

    public ConnectionStatusBar(AppCompatActivity activity, TextView pill) {
        this.activity = activity;
        this.pill = pill;
        this.connectivity = activity.getSystemService(ConnectivityManager.class);
        activity.getLifecycle().addObserver(this);
    }

    @Override
    public void onCreate(@NonNull LifecycleOwner owner) {
        if (connectivity == null) return;

        // Sit just below the status bar, over the screen (the screen does not move).
        ViewCompat.setOnApplyWindowInsetsListener(pill, (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.topMargin = top + dp(8);
            v.setLayoutParams(lp);
            return insets;
        });

        // Follows the phone's main connection, so switching Wi-Fi to mobile data is not "offline".
        connectivity.registerDefaultNetworkCallback(callback);
        // Starting offline shows nothing yet; the notice comes when something needs the internet.
        offline = connectivity.getActiveNetwork() == null;

        ConnectionNotice.requests().observe(owner, requestedAt -> {
            if (!ConnectionNotice.isFresh(requestedAt) || connectivity.getActiveNetwork() != null) return;
            offline = true;
            flash(R.string.status_offline_needed, R.drawable.ic_cloud_off,
                    R.color.status_offline_bg, R.color.status_offline_text, OFFLINE_NOTICE_MS);
        });
    }

    @Override
    public void onDestroy(@NonNull LifecycleOwner owner) {
        destroyed = true;
        pill.removeCallbacks(hide);
        if (connectivity != null) connectivity.unregisterNetworkCallback(callback);
    }

    private void onConnectionLost() {
        if (offline || destroyed) return;
        offline = true;
        flash(R.string.status_offline, R.drawable.ic_cloud_off,
                R.color.status_offline_bg, R.color.status_offline_text, OFFLINE_NOTICE_MS);
    }

    private void onConnectionBack() {
        if (!offline || destroyed) return;
        offline = false;
        flash(R.string.status_back_online, R.drawable.ic_cloud,
                R.color.status_online_bg, R.color.status_online_text, ONLINE_NOTICE_MS);
    }

    /** Fades the pill in with this message, then out again after {@code showMs}. */
    private void flash(int text, int icon, int background, int foreground, long showMs) {
        style(text, icon, background, foreground);
        pill.removeCallbacks(hide);
        pill.animate().cancel();
        if (pill.getVisibility() != View.VISIBLE) {
            pill.setAlpha(0f);
            pill.setVisibility(View.VISIBLE);
        }
        pill.animate().alpha(1f).setDuration(200).start();
        pill.postDelayed(hide, showMs);
    }

    private void style(int text, int icon, int background, int foreground) {
        Context context = pill.getContext();
        int fg = ContextCompat.getColor(context, foreground);
        pill.setText(text);
        pill.setTextColor(fg);
        pill.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(context, background)));
        Drawable d = ContextCompat.getDrawable(context, icon);
        if (d != null) {
            d = d.mutate();
            d.setBounds(0, 0, dp(16), dp(16));
            d.setTint(fg);
        }
        pill.setCompoundDrawablesRelative(d, null, null, null);
    }

    private int dp(int value) {
        return Math.round(value * pill.getResources().getDisplayMetrics().density);
    }
}
