package com.vitalflow.app.ui.meds;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.R;
import com.vitalflow.app.databinding.BottomSheetExactAlarmBinding;
import com.vitalflow.app.reminders.MedReminderScheduler;
import com.vitalflow.app.utils.UiUtils;

/**
 * "Get reminders on time?": on Android 12+ medication reminders ring at the exact minute only if the
 * user allows "Alarms &amp; reminders" for VitalFlow. Asked once; Settings shows the state afterwards.
 * Allowing it makes Android send a broadcast on which every reminder is set again.
 */
public class ExactAlarmSheet extends BottomSheetDialogFragment {

    private static final String TAG = "ExactAlarm";
    /** Phone setting: asked already. Kept in reminder_prefs, so logging out does not ask again. */
    private static final String PREFS = "reminder_prefs";
    private static final String KEY_ASKED = "exact_alarm_asked";

    private BottomSheetExactAlarmBinding binding;

    /** Shows the sheet if the permission is missing and the user has not been asked before. */
    public static void askOnce(FragmentManager fragmentManager, Context context) {
        if (MedReminderScheduler.canRingOnTime(context) || fragmentManager.isStateSaved()) return;
        if (context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ASKED, false)) return;
        if (fragmentManager.findFragmentByTag(TAG) != null) return;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ASKED, true).apply();
        new ExactAlarmSheet().show(fragmentManager, TAG);
    }

    /** Opens Android's "Alarms &amp; reminders" switch for VitalFlow. */
    public static void openSystemSetting(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:" + context.getPackageName()));
        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            context.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.getPackageName())));
        }
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = BottomSheetExactAlarmBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // ✕ closes it, like Back, a swipe down or a tap outside.
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        binding.btnAllowExact.setOnClickListener(v -> {
            openSystemSetting(requireContext());
            dismiss();
        });
        binding.btnExactNotNow.setOnClickListener(v -> dismiss());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
