package com.vitalflow.app.ui.focus;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.R;
import com.vitalflow.app.data.account.FocusAreas;
import com.vitalflow.app.data.account.FocusChoice;
import com.vitalflow.app.data.account.FocusCounts;
import com.vitalflow.app.data.account.FocusLogs;
import com.vitalflow.app.databinding.FragmentFocusAreasBinding;
import com.vitalflow.app.databinding.ItemFocusSwitchRowBinding;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.utils.AppLog;

import java.util.EnumMap;
import java.util.Map;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Settings › Focus areas: one switch per area, each saying what it turns on. Turning off an area
 * with logs asks first and says they're kept (nothing is ever deleted here). Changes apply at once.
 */
@AndroidEntryPoint
public class FocusAreasFragment extends Fragment {

    @Inject FocusAreas focus;
    @Inject FocusLogs logs;

    @Nullable private FragmentFocusAreasBinding binding;
    private final Map<FocusLook, ItemFocusSwitchRowBinding> rows = new EnumMap<>(FocusLook.class);
    private final CompositeDisposable disposables = new CompositeDisposable();
    @Nullable private FocusCounts counts;

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        Motion.drillDown(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentFocusAreasBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        FragmentFocusAreasBinding b = binding;
        if (b == null) return;
        View content = b.focusContent;
        int top = content.getPaddingTop(), bottom = content.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(b.getRoot(), (v, insets) -> {
            content.setPadding(content.getPaddingLeft(), top + insets.getInsets(WindowInsetsCompat.Type.statusBars()).top,
                    content.getPaddingRight(), bottom + insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom);
            return insets;
        });
        b.btnFocusBack.setOnClickListener(v -> NavHostFragment.findNavController(this).navigateUp());

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        rows.clear();
        b.focusList.removeAllViews();
        for (FocusLook look : FocusLook.values()) {
            ItemFocusSwitchRowBinding row = ItemFocusSwitchRowBinding.inflate(inflater, b.focusList, false);
            FocusRows.bind(row, look, getString(look.does));
            if (look == FocusLook.MEDICINES) row.getRoot().setBackground(null); // no line under the intro
            rows.put(look, row);
            b.focusList.addView(row.getRoot());
        }
        focus.choice().observe(getViewLifecycleOwner(), this::show);
        disposables.add(logs.counts().subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
                .subscribe(c -> counts = c, e -> AppLog.warn("FocusAreas", "Logs not counted", e)));
    }

    private void show(FocusChoice choice) {
        for (Map.Entry<FocusLook, ItemFocusSwitchRowBinding> entry : rows.entrySet()) {
            FocusLook look = entry.getKey();
            ItemFocusSwitchRowBinding row = entry.getValue();
            row.switchFocus.setOnCheckedChangeListener(null);
            row.switchFocus.setChecked(choice.has(look.area));
            row.switchFocus.setOnCheckedChangeListener((button, on) -> changed(look, on));
        }
    }

    private void changed(FocusLook look, boolean on) {
        int logged = counts == null ? 0 : counts.of(look.area);
        if (on || logged == 0) {
            focus.save(focus.get().with(look.area, on));
            return;
        }
        // Turning off an area with logs: say what goes and that the logs stay.
        String kept = keptText(look, logged);
        String body = look == FocusLook.CYCLE ? getString(R.string.focus_off_body_cycle, kept)
                : getString(R.string.focus_off_body, getString(look.label), kept);
        new MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_VitalFlow_Dialog)
                .setTitle(getString(R.string.focus_off_title, getString(look.label)))
                .setMessage(body)
                .setPositiveButton(R.string.focus_off_confirm, (d, w) -> focus.save(focus.get().with(look.area, false)))
                .setNegativeButton(android.R.string.cancel, null)
                .setOnDismissListener(d -> show(focus.get())) // Cancel, Back or outside: switch back on
                .show();
    }

    /** "Your 3 medicines", "Your 14 logged days"… for the confirm text. */
    private String keptText(FocusLook look, int n) {
        return switch (look) {
            case MEDICINES -> getResources().getQuantityString(R.plurals.focus_kept_meds, n, n);
            case CYCLE -> getResources().getQuantityString(R.plurals.focus_kept_days, n, n);
            case SLEEP -> getResources().getQuantityString(R.plurals.focus_kept_nights, n, n);
            case STEPS -> getResources().getQuantityString(R.plurals.focus_kept_days, n, n);
            default -> getResources().getQuantityString(R.plurals.focus_kept_readings, n, n);
        };
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        rows.clear();
        binding = null;
    }
}
