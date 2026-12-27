package com.vitalflow.app.ui.sleep;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.repository.DailyHealthRepository;
import com.vitalflow.app.databinding.BottomSheetLogSleepBinding;
import com.vitalflow.app.ui.home.Trend;
import com.vitalflow.app.ui.lumen.ChoiceChips;
import com.vitalflow.app.ui.lumen.LumenPickers;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.Goals;
import com.vitalflow.app.utils.UiUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Log sleep (docs/design/lumen-v5-steps-sleep-cycle.html): which night, when you went to bed and
 * woke up. Saved on the morning's day row and marked as the person's own, so Health Connect leaves
 * that night alone. Closes by ✕, Back, a swipe down or a tap outside.
 */
@AndroidEntryPoint
public class LogSleepSheet extends BottomSheetDialogFragment {

    public static final String TAG = "LogSleep";
    private static final String ARG_EVENING = "evening";
    private static final String STATE_EVENING = "evening", STATE_BED = "bed", STATE_WAKE = "wake";
    private static final String PICK_DATE = "sleep_night", PICK_BED = "sleep_bed", PICK_WAKE = "sleep_wake";
    private static final LocalTime DEFAULT_BED = LocalTime.of(23, 0), DEFAULT_WAKE = LocalTime.of(7, 0);

    @Inject DailyHealthRepository repository;
    @Nullable private BottomSheetLogSleepBinding binding;
    private final CompositeDisposable disposables = new CompositeDisposable();
    private LocalDate evening;
    private LocalTime bed = DEFAULT_BED, wake = DEFAULT_WAKE;
    /** What the morning's row holds now, once read. */
    @Nullable private DailyHealth stored;
    private boolean edited;

    /** @param evening the night to open on (the evening's date); null for last night */
    public static LogSleepSheet forNight(@Nullable LocalDate evening) {
        LogSleepSheet sheet = new LogSleepSheet();
        Bundle args = new Bundle();
        if (evening != null) args.putString(ARG_EVENING, evening.toString());
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = BottomSheetLogSleepBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        BottomSheetLogSleepBinding b = binding;
        if (b == null) return;
        LumenPickers.dropStale(getChildFragmentManager(), PICK_DATE, PICK_BED, PICK_WAKE);
        LocalDate lastNight = LocalDate.now().minusDays(1);
        String asked = getArguments() != null ? getArguments().getString(ARG_EVENING) : null;
        evening = asked != null ? LocalDate.parse(asked) : lastNight;
        if (state != null) {
            evening = LocalDate.parse(state.getString(STATE_EVENING, evening.toString()));
            bed = LocalTime.parse(state.getString(STATE_BED, bed.toString()));
            wake = LocalTime.parse(state.getString(STATE_WAKE, wake.toString()));
            edited = true;
        }

        b.btnCloseSheet.setOnClickListener(v -> dismiss());
        b.chipLastNight.setText(getString(R.string.sleep_log_last_night_chip, shortDate(lastNight)));
        showNightChoice(lastNight);
        ChoiceChips.tint(b.chipLastNight, R.color.lumen_wash_amber);
        ChoiceChips.tint(b.chipAnotherNight, R.color.lumen_wash_amber);
        b.chipLastNight.setOnClickListener(v -> chooseNight(lastNight));
        b.chipAnotherNight.setOnClickListener(v -> LumenPickers.date(getChildFragmentManager(), PICK_DATE,
                R.string.sleep_log_which_night, evening, picked -> {
                    if (binding == null) return;
                    // The night of today's evening hasn't happened yet.
                    boolean future = !picked.isBefore(LocalDate.now());
                    binding.tvNightError.setVisibility(future ? View.VISIBLE : View.GONE);
                    if (!future) chooseNight(picked);
                    else showNightChoice(lastNight);
                }));
        b.boxBedtime.setOnClickListener(v -> LumenPickers.time(requireContext(), getChildFragmentManager(), PICK_BED,
                R.string.sleep_log_bed_title, bed, t -> {
                    bed = t;
                    edited = true;
                    showTimes();
                }));
        b.boxWakeUp.setOnClickListener(v -> LumenPickers.time(requireContext(), getChildFragmentManager(), PICK_WAKE,
                R.string.sleep_log_woke_title, wake, t -> {
                    wake = t;
                    edited = true;
                    showTimes();
                }));
        b.btnSaveSleep.setOnClickListener(v -> save());
        b.btnRemoveSleep.setOnClickListener(v -> remove());
        showTimes();
        loadNight();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_EVENING, evening.toString());
        out.putString(STATE_BED, bed.toString());
        out.putString(STATE_WAKE, wake.toString());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }

    private void chooseNight(LocalDate night) {
        if (night.equals(evening) && stored != null) return;
        evening = night;
        edited = false;
        bed = DEFAULT_BED;
        wake = DEFAULT_WAKE;
        showNightChoice(LocalDate.now().minusDays(1));
        showTimes();
        loadNight();
    }

    private void showNightChoice(LocalDate lastNight) {
        BottomSheetLogSleepBinding b = binding;
        if (b == null) return;
        boolean isLast = evening.equals(lastNight);
        b.chipLastNight.setChecked(isLast);
        b.chipAnotherNight.setChecked(!isLast);
        b.chipAnotherNight.setText(isLast ? getString(R.string.sleep_log_another_night)
                : getString(R.string.sleep_log_night_of, shortDate(evening)));
    }

    /** Reads the morning's row: the times the person logged, or what Health Connect has. */
    private void loadNight() {
        stored = null;
        LocalDate morning = new SleepNight(evening, bed, wake).morning();
        disposables.add(repository.yourDayOnce(morning.toString())
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(day -> {
                    stored = day;
                    if (!edited) {
                        LocalTime start = SleepNight.time(day.getSleepStart());
                        LocalTime end = SleepNight.time(day.getSleepEnd());
                        if (start != null && end != null) {
                            bed = start;
                            wake = end;
                        }
                    }
                    showTimes();
                }, e -> AppLog.warn(TAG, "Night not read"), this::showTimes));
    }

    private void showTimes() {
        BottomSheetLogSleepBinding b = binding;
        if (b == null) return;
        DateTimeFormatter time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault());
        b.tvBedtime.setText(bed.format(time));
        b.tvWakeUp.setText(wake.format(time));
        SleepNight night = new SleepNight(evening, bed, wake);
        b.tvSleepTotal.setText(getString(R.string.sleep_log_asleep, SleepNight.format(night.minutes())));
        // Health Connect's figure for this night, which saving replaces.
        int fromHc = stored != null && !stored.isSleepByUser() ? Trend.sleepMinutes(stored.getSleepDuration()) : 0;
        b.tvSleepHcNote.setVisibility(fromHc > 0 ? View.VISIBLE : View.GONE);
        if (fromHc > 0) b.tvSleepHcNote.setText(getString(R.string.sleep_log_hc_note, SleepNight.format(fromHc)));
        b.btnRemoveSleep.setVisibility(stored != null && stored.isSleepByUser() ? View.VISIBLE : View.GONE);
    }

    private void save() {
        SleepNight night = new SleepNight(evening, bed, wake);
        if (night.unusual()) {
            new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_VitalFlow_Dialog)
                    .setTitle(R.string.sleep_log_check_title)
                    .setMessage(getString(R.string.sleep_log_check_body, SleepNight.format(night.minutes())))
                    .setPositiveButton(R.string.sleep_log_check_save, (d, w) -> write(night))
                    .setNegativeButton(R.string.sleep_log_check_change, null)
                    .show();
            return;
        }
        write(night);
    }

    private void write(SleepNight night) {
        View root = requireActivity().findViewById(android.R.id.content);
        android.content.Context app = requireContext().getApplicationContext();
        disposables.add(repository.logSleep(night.morning().toString(), night.stored(), night.storedStart(),
                        night.storedEnd(), Goals.water(requireContext()))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    snack(root, app, R.string.sleep_log_saved);
                    dismissAllowingStateLoss();
                }, e -> {
                    AppLog.error(TAG, "Sleep not saved", e);
                    snack(root, app, R.string.sleep_log_not_saved);
                }));
    }

    private void remove() {
        View root = requireActivity().findViewById(android.R.id.content);
        android.content.Context app = requireContext().getApplicationContext();
        LocalDate morning = new SleepNight(evening, bed, wake).morning();
        disposables.add(repository.clearSleep(morning.toString())
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    snack(root, app, R.string.sleep_log_removed);
                    dismissAllowingStateLoss();
                }, e -> {
                    AppLog.error(TAG, "Night not removed", e);
                    snack(root, app, R.string.sleep_log_not_saved);
                }));
    }

    private static void snack(View root, android.content.Context c, int message) {
        UiUtils.showCustomSnackbar(root, c, c.getString(message),
                androidx.core.content.ContextCompat.getColor(c, R.color.lumen_ink),
                androidx.core.content.ContextCompat.getColor(c, R.color.lumen_paper),
                R.drawable.ic_tb_moon, null, null);
    }

    private static String shortDate(LocalDate d) {
        return d.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()));
    }
}
