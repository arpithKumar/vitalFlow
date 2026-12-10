package com.vitalflow.app.ui.meds;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.utils.UiUtils;
import com.vitalflow.app.R;
import com.vitalflow.app.ui.lumen.LumenPickers;
import com.vitalflow.app.databinding.BottomSheetRestartMedBinding;
import com.vitalflow.app.utils.DateKeys;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

/**
 * "Restart <medication>": asks only for new start and end dates. The answer goes back through the
 * fragment result API (medication id and ISO dates), so it survives rotation.
 */
public class RestartMedBottomSheet extends BottomSheetDialogFragment {

    private static final String PICK_DATE = "pick_restart_date";

    private static final String TAG = "RestartMed";
    private static final String REQUEST = "restart_med_result";
    private static final String ARG_ID = "id";
    private static final String ARG_NAME = "name";
    private static final String KEY_START = "start";
    private static final String KEY_END = "end";

    private BottomSheetRestartMedBinding binding;
    private LocalDate start;
    @Nullable
    private LocalDate end;

    public interface Answer {
        void onRestart(String medId, LocalDate start, @Nullable LocalDate end);
    }

    public static void ask(FragmentManager fragmentManager, LifecycleOwner owner, String medId, String medName,
                           Answer answer) {
        if (fragmentManager.isStateSaved()) return;
        listen(fragmentManager, owner, answer);
        if (fragmentManager.findFragmentByTag(TAG) != null) return;
        RestartMedBottomSheet sheet = new RestartMedBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_ID, medId);
        args.putString(ARG_NAME, medName);
        sheet.setArguments(args);
        sheet.show(fragmentManager, TAG);
    }

    /** Re-attaches the listener after the screen is recreated while the sheet is open. */
    public static void listen(FragmentManager fragmentManager, LifecycleOwner owner, Answer answer) {
        fragmentManager.setFragmentResultListener(REQUEST, owner, (key, result) -> {
            LocalDate start = DateKeys.parseDay(result.getString(KEY_START));
            if (start == null) return;
            answer.onRestart(result.getString(ARG_ID), start, DateKeys.parseDay(result.getString(KEY_END)));
        });
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setStyle(STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
        start = savedInstanceState != null ? DateKeys.parseDay(savedInstanceState.getString(KEY_START)) : null;
        if (start == null) start = LocalDate.now();
        end = savedInstanceState != null ? DateKeys.parseDay(savedInstanceState.getString(KEY_END)) : null;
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
        binding = BottomSheetRestartMedBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // ✕ closes it, like Back, a swipe down or a tap outside.
        binding.btnCloseSheet.setOnClickListener(v -> dismiss());
        binding.tvRestartTitle.setText(getString(R.string.restart_title, requireArguments().getString(ARG_NAME)));
        binding.rowRestartStart.setOnClickListener(v -> pick(true));
        binding.rowRestartEnd.setOnClickListener(v -> pick(false));
        binding.btnRestartNoEnd.setOnClickListener(v -> {
            end = null;
            showDates();
        });
        if (savedInstanceState != null) LumenPickers.dropStale(getChildFragmentManager(), PICK_DATE);
        binding.btnRestartCancel.setOnClickListener(v -> dismiss());
        binding.btnRestartConfirm.setOnClickListener(v -> confirm());
        showDates();
    }

    private void pick(boolean isStart) {
        LocalDate shown = isStart || end == null ? start : end;
        LumenPickers.date(getChildFragmentManager(), PICK_DATE, isStart ? R.string.add_med_starts : R.string.add_med_ends,
                shown, picked -> {
                    if (binding == null) return;
                    if (isStart) start = picked;
                    else end = picked;
                    showDates();
                });
    }

    private void showDates() {
        DateTimeFormatter format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM);
        binding.btnRestartNoEnd.setVisibility(end == null ? View.GONE : View.VISIBLE);
        String startText = start.equals(LocalDate.now())
                ? getString(R.string.restart_today, start.format(format)) : start.format(format);
        binding.rowRestartStart.setText(getString(R.string.restart_start, startText));
        binding.rowRestartEnd.setText(getString(R.string.restart_end,
                end == null ? getString(R.string.restart_no_end) : end.format(format)));
        binding.tvRestartError.setVisibility(endBeforeStart() ? View.VISIBLE : View.GONE);
    }

    private boolean endBeforeStart() {
        return end != null && end.isBefore(start);
    }

    private void confirm() {
        if (endBeforeStart()) return;
        Bundle result = new Bundle();
        result.putString(ARG_ID, requireArguments().getString(ARG_ID));
        result.putString(KEY_START, DateKeys.day(start));
        if (end != null) result.putString(KEY_END, DateKeys.day(end));
        getParentFragmentManager().setFragmentResult(REQUEST, result);
        dismiss();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_START, DateKeys.day(start));
        if (end != null) outState.putString(KEY_END, DateKeys.day(end));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
