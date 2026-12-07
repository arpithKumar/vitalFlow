package com.vitalflow.app.ui.healthdata;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.health.connect.client.HealthConnectClient;

import com.vitalflow.app.ui.theme.ThemeMode;
import com.vitalflow.app.databinding.ActivityHealthDataUseBinding;

/**
 * Explains how VitalFlow uses health data. Health Connect refuses to show its permission screen unless
 * the app declares this screen (see the manifest), and links to it as the app's privacy policy.
 *
 * <p>It shows no personal data, so the app lock does not cover it.
 */
public class HealthDataUseActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeMode.applyOled(this);
        super.onCreate(savedInstanceState);
        ActivityHealthDataUseBinding binding = ActivityHealthDataUseBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Padding on the scroll view itself, so scrolled content stops below the status bar instead of
        // passing under it. Both sides get the same padding, so a cutout does not push it off centre.
        ViewCompat.setOnApplyWindowInsetsListener(binding.healthDataScroll, (scroll, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            int side = Math.max(bars.left, bars.right);
            scroll.setPadding(side, bars.top, side, bars.bottom);
            return insets;
        });

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnDone.setOnClickListener(v -> finish());

        // Package visibility hides Health Connect from resolveActivity(), so ask the SDK instead.
        if (HealthConnectClient.getSdkStatus(this) != HealthConnectClient.SDK_AVAILABLE) {
            binding.btnOpenHealthConnect.setVisibility(View.GONE);
        } else {
            binding.btnOpenHealthConnect.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(HealthConnectClient.getHealthConnectSettingsAction()));
                } catch (ActivityNotFoundException e) {
                    v.setVisibility(View.GONE);
                }
            });
        }
    }
}
