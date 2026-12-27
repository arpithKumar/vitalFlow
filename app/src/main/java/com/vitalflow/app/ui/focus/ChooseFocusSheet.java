package com.vitalflow.app.ui.focus;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.vitalflow.app.R;
import com.vitalflow.app.data.account.FocusAreas;
import com.vitalflow.app.data.account.FocusChoice;
import com.vitalflow.app.data.account.FocusCounts;
import com.vitalflow.app.data.account.FocusLogs;
import com.vitalflow.app.databinding.BottomSheetChooseFocusBinding;
import com.vitalflow.app.databinding.ItemFocusSwitchRowBinding;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.UiUtils;

import java.util.EnumMap;
import java.util.Map;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Asked once on Home of people who used VitalFlow before focus areas: the areas they've logged
 * come ticked (never from gender). Save keeps that; "Keep everything on", ✕, Back or a tap
 * outside change nothing. Either way it isn't asked again (Settings › Focus areas changes it later).
 */
@AndroidEntryPoint
public class ChooseFocusSheet extends BottomSheetDialogFragment {

    private static final String TAG = "ChooseFocus";
    private static final String OTHER_SHEETS = "AppLockOffer";
    private static final String STATE_CHOICE = "choice";

    @Inject FocusAreas focus;
    @Inject FocusLogs logs;

    @Nullable private BottomSheetChooseFocusBinding binding;
    private final Map<FocusLook, ItemFocusSwitchRowBinding> rows = new EnumMap<>(FocusLook.class);
    private final CompositeDisposable disposables = new CompositeDisposable();
    /** The choice on screen; null until the logs are counted. */
    @Nullable private FocusChoice choice;

    public static void showIfDue(FragmentManager fragments, FocusAreas focus) {
        if (fragments.isStateSaved() || fragments.findFragmentByTag(TAG) != null
                || fragments.findFragmentByTag(OTHER_SHEETS) != null || !focus.shouldAsk()) return;
        new ChooseFocusSheet().show(fragments, TAG);
    }

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        setStyle(BottomSheetDialogFragment.STYLE_NORMAL, R.style.CustomBottomSheetDialogTheme);
        if (state != null && state.getString(STATE_CHOICE) != null) choice = FocusChoice.parse(state.getString(STATE_CHOICE));
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = BottomSheetChooseFocusBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onStart() {
        super.onStart();
        UiUtils.expandFully(this);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        BottomSheetChooseFocusBinding b = binding;
        if (b == null) return;
        // Only an answer counts as asked (Save, Keep, ✕, Back or a tap outside): a sheet that
        // closes on its own, or an app closed while it's open, asks again next time.
        b.btnCloseSheet.setOnClickListener(v -> answered());
        b.btnFocusKeep.setOnClickListener(v -> answered());
        b.btnFocusSave.setOnClickListener(v -> {
            if (choice != null) focus.save(choice);
            dismiss();
        });
        b.btnFocusSave.setEnabled(false);
        disposables.add(logs.counts().subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::show, e -> {
                    AppLog.warn(TAG, "Logs not counted", e);
                    show(new FocusCounts());
                }));
    }

    /** Keeps everything as it is and doesn't ask again. */
    private void answered() {
        focus.keepEverything();
        dismiss();
    }

    @Override
    public void onCancel(@NonNull android.content.DialogInterface dialog) {
        super.onCancel(dialog); // Back or a tap outside: an answer too
        focus.keepEverything();
    }

    private void show(FocusCounts counts) {
        BottomSheetChooseFocusBinding b = binding;
        if (b == null) return;
        if (choice == null) choice = counts.logged();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        b.focusList.removeAllViews();
        rows.clear();
        for (FocusLook look : FocusLook.values()) {
            ItemFocusSwitchRowBinding row = ItemFocusSwitchRowBinding.inflate(inflater, b.focusList, false);
            FocusRows.bind(row, look, loggedText(look, counts.of(look.area)));
            row.switchFocus.setChecked(choice.has(look.area));
            row.switchFocus.setOnCheckedChangeListener((button, on) -> {
                choice = choice.with(look.area, on);
                showSave();
            });
            rows.put(look, row);
            b.focusList.addView(row.getRoot());
        }
        showSave();
    }

    /** Save needs at least one area ("Keep everything on" is there otherwise). */
    private void showSave() {
        if (binding != null) binding.btnFocusSave.setEnabled(choice != null && !choice.stored().isEmpty());
    }

    /** "You have 3 medicines", "14 logged days", "Nothing logged yet". */
    private String loggedText(FocusLook look, int n) {
        if (n == 0) return getString(R.string.focus_logged_none);
        return switch (look) {
            case MEDICINES -> getResources().getQuantityString(R.plurals.focus_logged_meds, n, n);
            case CYCLE, STEPS -> getResources().getQuantityString(R.plurals.focus_logged_days, n, n);
            case SLEEP -> getResources().getQuantityString(R.plurals.focus_logged_nights, n, n);
            case FITNESS -> getResources().getQuantityString(R.plurals.focus_logged_workouts, n, n);
            default -> getResources().getQuantityString(R.plurals.focus_logged_readings, n, n);
        };
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        if (choice != null) out.putString(STATE_CHOICE, choice.stored());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        rows.clear();
        binding = null;
    }
}
