package com.vitalflow.app.ui.lumen;

import android.content.Context;
import android.text.format.DateFormat;

import androidx.annotation.StringRes;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.function.Consumer;

/**
 * The app's date and time pickers: Material 3's, which take the Lumen colours, shapes and fonts
 * from the theme. A picker left open when the phone was turned would come back without anyone to
 * receive the choice, so {@link #dropStale} closes it (the person just picks again).
 */
public final class LumenPickers {

    private LumenPickers() {
    }

    /** A day. The picker works in UTC midnights; the day is the same whatever the phone's zone. */
    public static void date(FragmentManager fm, String tag, @StringRes int title, LocalDate selected,
                            Consumer<LocalDate> onPicked) {
        if (fm.isStateSaved() || fm.findFragmentByTag(tag) != null) return;
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(title)
                .setSelection(selected.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
                .build();
        picker.addOnPositiveButtonClickListener(millis ->
                onPicked.accept(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()));
        picker.show(fm, tag);
    }

    /** A time of day, in the phone's 12- or 24-hour style. */
    public static void time(Context context, FragmentManager fm, String tag, @StringRes int title, LocalTime current,
                            Consumer<LocalTime> onPicked) {
        if (fm.isStateSaved() || fm.findFragmentByTag(tag) != null) return;
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(DateFormat.is24HourFormat(context) ? TimeFormat.CLOCK_24H : TimeFormat.CLOCK_12H)
                .setHour(current.getHour())
                .setMinute(current.getMinute())
                .setTitleText(title)
                .build();
        picker.addOnPositiveButtonClickListener(v -> onPicked.accept(LocalTime.of(picker.getHour(), picker.getMinute())));
        picker.show(fm, tag);
    }

    /** Closes pickers with these tags that came back after the screen was recreated. */
    public static void dropStale(FragmentManager fm, String... tags) {
        for (String tag : tags) {
            Fragment f = fm.findFragmentByTag(tag);
            if (f instanceof DialogFragment) ((DialogFragment) f).dismissAllowingStateLoss();
        }
    }
}
