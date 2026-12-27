package com.vitalflow.app.ui.profile;

import android.view.View;
import android.widget.Switch;

import androidx.annotation.NonNull;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;

import com.google.android.material.materialswitch.MaterialSwitch;

/**
 * A settings row with a switch on the right: tapping anywhere on the row flips the switch, and
 * screen readers hear the row (title and summary) as one switch with its state.
 */
public final class SwitchRow {

    private SwitchRow() {
    }

    public static void bind(View row, MaterialSwitch toggle) {
        row.setOnClickListener(v -> {
            if (toggle.isEnabled()) toggle.toggle();
        });
        ViewCompat.setAccessibilityDelegate(row, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Switch.class.getName());
                info.setCheckable(true);
                info.setChecked(toggle.isChecked() ? AccessibilityNodeInfoCompat.CHECKED_STATE_TRUE
                        : AccessibilityNodeInfoCompat.CHECKED_STATE_FALSE);
                info.setEnabled(toggle.isEnabled());
            }
        });
    }
}
