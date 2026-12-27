package com.vitalflow.app.ui.period;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.ui.main.DockActions;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.R;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.databinding.FragmentPeriodBinding;
import com.vitalflow.app.utils.ConnectionNotice;
import com.vitalflow.app.utils.UiUtils;
import com.vitalflow.app.ui.lumen.StatusBarFit;
import com.vitalflow.app.workers.SyncWorker;

import java.util.Collections;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.disposables.SerialDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * The Cycle screen: calendar, summary and history, and the AI plan. Every change to the period
 * logs (saved here, downloaded by sync, restored from Excel) is worked out off the main thread
 * into a {@link CyclePrediction} and handed to each section.
 */
@AndroidEntryPoint
public class PeriodFragment extends Fragment implements DockActions {

    @javax.inject.Inject
    com.vitalflow.app.data.people.PeopleRepository people;

    @javax.inject.Inject
    com.vitalflow.app.data.people.CurrentPerson currentPerson;

    private static final String TAG = "PeriodFragment";
    private static final String LOG_SHEET = "PeriodLogSheet";

    private PeriodViewModel viewModel;
    private FragmentPeriodBinding binding;
    private final CompositeDisposable disposables = new CompositeDisposable();
    /** Newer logs cancel a calculation still running for older ones. */
    private final SerialDisposable calculating = new SerialDisposable();
    private final List<CycleSection> sections = new ArrayList<>();
    /** The latest worked-out logs, for the dock's "Log symptoms" (starts from today's entry). */
    @Nullable private CyclePrediction latest;

    @Nullable
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.tab(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentPeriodBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        com.vitalflow.app.ui.people.WhoseBanner.bind(getViewLifecycleOwner(), binding.whose, people, currentPerson,
                com.vitalflow.app.R.string.whose_cycle, "Cycle");
        // The AI coach makes plans for you only (the assistant is yours only).
        people.shown().observe(getViewLifecycleOwner(), shown -> {
            if (binding != null) binding.cardCoach.setVisibility(shown.isYou() ? View.VISIBLE : View.GONE);
        });
        viewModel = new ViewModelProvider(this).get(PeriodViewModel.class);

        StatusBarFit.apply(binding.getRoot(), binding.cycleContent, binding.statusScrim, binding.cycleScroll, binding.swipeRefresh);
        // The end of the page clears the system navigation too (three buttons need more room).
        UiUtils.clearNavigationBar(binding.cycleContent);
        binding.btnBack.setOnClickListener(v -> Navigation.findNavController(view).navigateUp());
        setupPullToRefresh();

        sections.add(new CalendarSection(this, binding));
        sections.add(new SummarySection(this, binding));
        sections.add(new PlanSection(this, binding, viewModel));

        viewModel.getLogs().observe(getViewLifecycleOwner(), this::showLogs);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        calculating.set(null);
        disposables.clear();
        for (CycleSection section : sections) section.release();
        sections.clear();
        binding = null;
    }

    /** Dock: "Log symptoms" for today, starting from what is logged today. */
    @Override
    public void onDockPrimary() {
        if (binding == null) return;
        String today = DateKeys.today();
        openLogSheet(Collections.singletonList(today), latest != null ? latest.logsByDate.get(today) : null);
    }

    /** Work for this screen's view; cleared when the view goes. */
    CompositeDisposable disposables() {
        return disposables;
    }

    /**
     * The sheet to log flow and symptoms for these days (date keys). With one day that already has
     * an entry, the sheet starts from it.
     */
    void openLogSheet(List<String> keys, @Nullable PeriodLog existing) {
        openLogSheet(keys, existing, PeriodEntry.Flow.NOT_CHOSEN);
    }

    /** As above; a new entry opens with {@code preset} flow chosen ("Log period": Medium). */
    void openLogSheet(List<String> keys, @Nullable PeriodLog existing, PeriodEntry.Flow preset) {
        if (getChildFragmentManager().findFragmentByTag(LOG_SHEET) != null) return;
        BottomSheetPeriodLog.newInstance(keys, keys.size() == 1 ? existing : null, preset)
                .show(getChildFragmentManager(), LOG_SHEET);
    }

    /** Saves the sheet's entries (one per selected day); the live query then refreshes the screen. */
    void saveLogs(List<PeriodLog> logs) {
        List<Completable> saves = new ArrayList<>();
        for (PeriodLog log : logs) saves.add(viewModel.insertPeriodLogCompletable(log));
        disposables.add(Completable.merge(saves)
                .subscribeOn(Schedulers.io())
                .subscribe(() -> { }, e -> AppLog.error(TAG, "Period logs not saved", e)));
    }

    /** "Clear day" in the sheet: removes the day's log, with Undo. */
    void clearDay(PeriodLog log) {
        disposables.add(viewModel.deletePeriodLog(log.date)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    if (binding == null) return;
                    Context c = requireContext();
                    UiUtils.showCustomSnackbar(binding.getRoot(), c, getString(R.string.cycle_log_cleared),
                            ContextCompat.getColor(c, R.color.lumen_ink), ContextCompat.getColor(c, R.color.lumen_signal),
                            R.drawable.ic_tb_trash, null, v -> saveLogs(Collections.singletonList(log)));
                }, e -> AppLog.error(TAG, "Period log not cleared", e)));
    }

    private void showLogs(@Nullable List<PeriodLog> logs) {
        List<PeriodLog> copy = logs != null ? new ArrayList<>(logs) : new ArrayList<>();
        calculating.set(Single.fromCallable(() -> CyclePrediction.of(copy, LocalDate.now()))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(prediction -> {
                    if (binding == null) return;
                    latest = prediction;
                    for (CycleSection section : sections) section.show(prediction);
                }, e -> AppLog.error(TAG, "Cycle data not shown", e)));
    }

    private void setupPullToRefresh() {
        binding.swipeRefresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.lumen_hue_magenta));
        binding.swipeRefresh.setOnRefreshListener(() -> {
            ConnectionNotice.internetNeeded();
            WorkManager.getInstance(requireContext()).enqueue(new OneTimeWorkRequest.Builder(SyncWorker.class).build());
            binding.swipeRefresh.postDelayed(() -> {
                if (binding != null) binding.swipeRefresh.setRefreshing(false);
            }, 1500);
        });
    }
}
