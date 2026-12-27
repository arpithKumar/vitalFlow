package com.vitalflow.app.ui.meds;

import java.util.Collections;
import androidx.recyclerview.widget.ConcatAdapter;
import java.time.LocalDate;
import com.vitalflow.app.utils.DoseSchedule;
import com.vitalflow.app.utils.MedSchedule;

import androidx.core.content.ContextCompat;

import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import com.facebook.shimmer.ShimmerFrameLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.chip.Chip;
import com.vitalflow.app.R;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.repository.DoseTaking;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.databinding.FragmentMedsBinding;
import com.vitalflow.app.ui.lumen.StatusBarFit;
import com.vitalflow.app.ui.main.DockActions;
import com.vitalflow.app.ui.privacy.AiConsentSheet;
import com.vitalflow.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import dagger.hilt.android.AndroidEntryPoint;

@AndroidEntryPoint
public class MedsFragment extends Fragment implements DockActions {

    @javax.inject.Inject
    com.vitalflow.app.data.people.PeopleRepository people;

    @javax.inject.Inject
    com.vitalflow.app.data.people.CurrentPerson currentPerson;

    private MedsViewModel viewModel;
    private GeminiRepository geminiRepository;

    private FragmentMedsBinding binding;
    private MedsAdapter adapter;
    /** Shown instead of the active list when only upcoming or ended medications exist. */
    private MedSectionHeaderAdapter nothingDueHeader;
    private MedSectionHeaderAdapter notTodayHeader;
    private InactiveMedsAdapter notTodayAdapter;
    private MedSectionHeaderAdapter upcomingHeader;
    private InactiveMedsAdapter upcomingAdapter;
    private MedSectionHeaderAdapter endedHeader;
    private InactiveMedsAdapter endedAdapter;
    private List<Medication> allMeds = new ArrayList<>();


    private PrescriptionScan scan;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Motion.tab(this);
        scan = new PrescriptionScan(this, () -> geminiRepository, savedInstanceState);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        scan.saveState(outState);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentMedsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        com.vitalflow.app.ui.people.WhoseBanner.bind(getViewLifecycleOwner(), binding.whose, people, currentPerson,
                com.vitalflow.app.R.string.whose_meds, "Medicines");
        viewModel = new ViewModelProvider(this).get(MedsViewModel.class);
        geminiRepository = viewModel.getGeminiRepository();

        StatusBarFit.padTop(binding.getRoot(), binding.headerContent, binding.swipeRefresh);
        binding.btnBack.setOnClickListener(v -> Navigation.findNavController(view).popBackStack());
        setupRecyclerView();

        // Start shimmer skeleton while waiting for first data
        startShimmer();

        // OBSERVE DATABASE
        viewModel.getAllMedications().observe(getViewLifecycleOwner(), meds -> {
            stopShimmer();
            this.allMeds = meds;
            checkDailyResets(meds);
            applyFilters();
        });


        setupSwipeActions();
        // The add/edit sheet saves by itself and reports here, also after the phone was turned.
        getChildFragmentManager().setFragmentResultListener(AddMedBottomSheet.RESULT_SAVED, getViewLifecycleOwner(),
                (key, result) -> {
                    Toast.makeText(requireContext(), R.string.meds_saved, Toast.LENGTH_SHORT).show();
                    // Reminders are set by MedReminderScheduler when the table changes; on Android 12+
                    // ask once whether they may ring at the exact minute.
                    ExactAlarmSheet.askOnce(getChildFragmentManager(), requireContext());
                });
        // Re-attach to a restart sheet that was open when the screen was recreated.
        RestartMedBottomSheet.listen(getChildFragmentManager(), getViewLifecycleOwner(), this::restartMedication);
        setupPullToRefresh();

        binding.btnMedHistory.setOnClickListener(v ->
                MedHistoryBottomSheet.newInstanceAll()
                        .show(getChildFragmentManager(), "med_history"));

        binding.chipGroupFilters.setOnCheckedStateChangeListener((group, checkedId) -> applyFilters());
    }

    private void setupPullToRefresh() {
        binding.swipeRefresh.setColorSchemeColors(
                androidx.core.content.ContextCompat.getColor(requireContext(), R.color.lumen_action));
        binding.swipeRefresh.setOnRefreshListener(() -> {
            com.vitalflow.app.utils.ConnectionNotice.internetNeeded();
            androidx.work.OneTimeWorkRequest syncWork =
                    new androidx.work.OneTimeWorkRequest.Builder(
                            com.vitalflow.app.workers.SyncWorker.class).build();
            androidx.work.WorkManager.getInstance(requireContext()).enqueue(syncWork);
            binding.swipeRefresh.postDelayed(
                    () -> { if (binding != null) binding.swipeRefresh.setRefreshing(false); },
                    1500);
        });
    }

    private void checkDailyResets(List<Medication> meds) {
        for (Medication m : meds) {
            String previousDate = m.getLastActionDate();
            m.checkDailyReset();
            // If the date changed, it means the logic ran and reset the counters
            if (!m.getLastActionDate().equals(previousDate)) {
                viewModel.insertMedication(m);
            }
        }
    }

    /** Dock: "Add medication". */
    @Override
    public void onDockPrimary() {
        if (binding != null) showAddSheet(null);
    }

    /** Dock: scan a prescription. The photo goes to Gemini, so consent is asked first. */
    @Override
    public void onDockSecondary() {
        if (binding == null) return;
        AiConsentSheet.ensure(getChildFragmentManager(), getViewLifecycleOwner(), requireContext(), scan::start);
    }

    private void showAddSheet(Medication medToEdit) {
        if (medToEdit == null) AddMedBottomSheet.showNew(getChildFragmentManager());
        else AddMedBottomSheet.showEdit(getChildFragmentManager(), medToEdit.getId());
    }

    private void applyFilters() {
        LocalDate today = LocalDate.now();
        List<Medication> activeMeds = allMeds.stream()
                .filter(m -> MedSchedule.isScheduledOn(m, today))
                .collect(Collectors.toList());

        int checkedId = binding.chipGroupFilters.getCheckedChipId();
        List<Medication> filteredList;

        if (checkedId == R.id.chipMorning) filteredList = MedSchedule.inPartOfDay(activeMeds, DoseSchedule.MORNING);
        else if (checkedId == R.id.chipAfternoon)
            filteredList = MedSchedule.inPartOfDay(activeMeds, DoseSchedule.AFTERNOON);
        else if (checkedId == R.id.chipEvening)
            filteredList = MedSchedule.inPartOfDay(activeMeds, DoseSchedule.EVENING);
        else if (checkedId == R.id.chipNight) filteredList = MedSchedule.inPartOfDay(activeMeds, DoseSchedule.NIGHT);
        else {
            filteredList = new ArrayList<>(activeMeds);
            if (checkedId == -1) binding.chipAll.setChecked(true);
        }

        updateChipVisuals(binding.chipGroupFilters.getCheckedChipId(), filteredList.size());

        List<Medication> notToday = MedSchedule.notToday(allMeds, today);
        notTodayHeader.show(notToday.isEmpty() ? null : getString(R.string.meds_section_not_today, notToday.size()));
        notTodayAdapter.submitList(notTodayHeader.isExpanded() ? notToday : Collections.emptyList());
        List<Medication> upcoming = MedSchedule.upcoming(allMeds, today);
        List<Medication> ended = MedSchedule.ended(allMeds, today);
        upcomingHeader.show(upcoming.isEmpty() ? null : getString(R.string.meds_section_upcoming, upcoming.size()));
        upcomingAdapter.submitList(upcomingHeader.isExpanded() ? upcoming : Collections.emptyList());
        endedHeader.show(ended.isEmpty() ? null : getString(R.string.meds_section_ended, ended.size()));
        endedAdapter.submitList(endedHeader.isExpanded() ? ended : Collections.emptyList());
        boolean hasInactive = !notToday.isEmpty() || !upcoming.isEmpty() || !ended.isEmpty();

        if (filteredList.isEmpty() && !hasInactive) {
            if (allMeds.isEmpty()) {
                com.vitalflow.app.data.people.Person shown = people.shownNow();
                if (shown != null) {
                    binding.tvEmptyTitle.setText(getString(R.string.meds_empty_for, shown.firstName()));
                    binding.tvEmptySubtitle.setText(R.string.meds_empty_for_body);
                } else {
                    binding.tvEmptyTitle.setText(R.string.meds_empty_title);
                    binding.tvEmptySubtitle.setText(R.string.meds_empty_hint);
                }
                binding.scrollFilters.setVisibility(View.GONE);
                binding.tvSwipeHint.setVisibility(View.GONE);
            } else {
                binding.tvEmptyTitle.setText(R.string.meds_empty_filter_title);
                binding.tvEmptySubtitle.setText(R.string.meds_empty_filter_hint);
                binding.scrollFilters.setVisibility(View.VISIBLE);
                binding.tvSwipeHint.setVisibility(View.GONE);
            }
            binding.layoutEmpty.setVisibility(View.VISIBLE);
            binding.rvMeds.setVisibility(View.GONE);
        } else {
            binding.layoutEmpty.setVisibility(View.GONE);
            binding.scrollFilters.setVisibility(View.VISIBLE);
            binding.tvSwipeHint.setVisibility(filteredList.isEmpty() ? View.GONE : View.VISIBLE);
            binding.rvMeds.setVisibility(View.VISIBLE);
            nothingDueHeader.show(filteredList.isEmpty() ? getString(R.string.meds_nothing_due) : null);
            adapter.updateList(filteredList, partFor(checkedId));
        }
    }

    /** The part of the day a filter chip stands for; null for All. */
    @Nullable
    private static String partFor(int chipId) {
        if (chipId == R.id.chipMorning) return DoseSchedule.MORNING;
        if (chipId == R.id.chipAfternoon) return DoseSchedule.AFTERNOON;
        if (chipId == R.id.chipEvening) return DoseSchedule.EVENING;
        if (chipId == R.id.chipNight) return DoseSchedule.NIGHT;
        return null;
    }

    /** The chosen filter shows its count ("Morning (2)"). */
    private void updateChipVisuals(int activeChipId, int count) {
        // No resize animation here: it ran while the text changed and left labels cut off ("Mornir").
        Chip[] chips = {binding.chipAll, binding.chipMorning, binding.chipAfternoon, binding.chipEvening,
                binding.chipNight};
        int[] names = {R.string.meds_filter_all, R.string.meds_filter_morning, R.string.meds_filter_afternoon,
                R.string.meds_filter_evening, R.string.meds_filter_night};
        for (int i = 0; i < chips.length; i++) {
            String name = getString(names[i]);
            chips[i].setText(chips[i].getId() == activeChipId ? getString(R.string.meds_filter_count, name, count) : name);
        }
    }

    /**
     * One dose taken, from the card's button or a swipe: counted, saved and logged in the history,
     * with Undo taking all of it back. When today's doses are already taken nothing is saved or
     * logged, and {@code restoreCard} puts a swiped card back.
     */
    private void takeDose(Medication med, @Nullable Runnable restoreCard) {
        String oldStatus = med.getStatus();
        int oldTaken = med.getTimesTakenToday();
        int oldStock = med.getPillsLeft();
        DoseTaking.Result result = DoseTaking.takeOne(med);
        if (result == DoseTaking.Result.NOT_TAKEN) {
            if (restoreCard != null) restoreCard.run();
            Toast.makeText(requireContext(), R.string.meds_all_doses_taken, Toast.LENGTH_SHORT).show();
            return;
        }
        viewModel.noteTaken(med, result);
        viewModel.insertMedication(med);
        viewModel.recordHistory(med, "TAKEN");
        binding.getRoot().performHapticFeedback(
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                        ? HapticFeedbackConstants.CONFIRM
                        : HapticFeedbackConstants.VIRTUAL_KEY);
        UiUtils.showCustomSnackbar(binding.getRoot(), requireContext(), getString(R.string.meds_marked_taken),
                ContextCompat.getColor(requireContext(), R.color.lumen_ink),
                ContextCompat.getColor(requireContext(), R.color.lumen_signal),
                R.drawable.ic_tb_check, null,
                v -> {
                    med.setDbStatus(oldStatus);
                    med.setTimesTakenToday(oldTaken);
                    med.setPillsLeft(oldStock);
                    viewModel.forgetTake(med);
                    viewModel.insertMedication(med);
                    viewModel.undoHistory(med, "TAKEN");
                });
    }

    private void setupRecyclerView() {
        adapter = new MedsAdapter(new MedsAdapter.OnMedClickListener() {
            @Override
            public void onStatusChange(Medication med, String newStatus) {
                if ("TAKEN".equals(newStatus)) {
                    takeDose(med, null);
                    return;
                }
                if ("SKIPPED".equals(newStatus)) {
                    med.setDbStatus("SKIPPED");
                } else if ("PENDING".equals(newStatus)) {
                    if (med.getTimesTakenToday() > 0) {
                        // A pill goes back only if one was used; the history entry goes too.
                        viewModel.untakeOne(med);
                        viewModel.undoHistory(med, "TAKEN");
                    }
                    med.setDbStatus("PENDING");
                }

                viewModel.insertMedication(med);

                // Audit log: SKIPPED here; TAKEN is recorded in takeDose
                if ("SKIPPED".equals(newStatus)) {
                    viewModel.recordHistory(med, newStatus);
                }
            }

            @Override
            public void onCardClick(Medication med) {
                showAddSheet(med);
            }
        });

        InactiveMedsAdapter.Listener inactiveListener = new InactiveMedsAdapter.Listener() {
            @Override
            public void onRestart(Medication med) {
                RestartMedBottomSheet.ask(getChildFragmentManager(), getViewLifecycleOwner(),
                        med.getId(), med.getName(), MedsFragment.this::restartMedication);
            }

            @Override
            public void onEdit(Medication med) {
                showAddSheet(med);
            }
        };
        nothingDueHeader = new MedSectionHeaderAdapter(null);
        notTodayHeader = new MedSectionHeaderAdapter(expanded -> applyFilters());
        notTodayAdapter = new InactiveMedsAdapter(InactiveMedsAdapter.Mode.NOT_TODAY, inactiveListener);
        upcomingHeader = new MedSectionHeaderAdapter(expanded -> applyFilters());
        upcomingAdapter = new InactiveMedsAdapter(InactiveMedsAdapter.Mode.UPCOMING, inactiveListener);
        endedHeader = new MedSectionHeaderAdapter(expanded -> applyFilters());
        endedAdapter = new InactiveMedsAdapter(InactiveMedsAdapter.Mode.ENDED, inactiveListener);

        binding.rvMeds.setLayoutManager(new LinearLayoutManager(getContext()));
        // The last card clears the system navigation too (three buttons need more room).
        UiUtils.clearNavigationBar(binding.rvMeds);
        binding.rvMeds.setAdapter(new ConcatAdapter(nothingDueHeader, adapter,
                notTodayHeader, notTodayAdapter, upcomingHeader, upcomingAdapter, endedHeader, endedAdapter));
    }

    /** Brings an ended medication back with new dates; everything else about it is kept. */
    private void restartMedication(String medId, LocalDate start, @Nullable LocalDate end) {
        for (Medication med : allMeds) {
            if (!med.getId().equals(medId)) continue;
            MedSchedule.restart(med, start, end, LocalDate.now());
            viewModel.insertMedication(med);
            if (binding != null) {
                Toast.makeText(requireContext(), getString(R.string.restart_done, med.getName()), Toast.LENGTH_SHORT).show();
            }
            return;
        }
    }

    /** Left: delete (with Undo). Right: take a dose. */
    private void setupSwipeActions() {
        MedSwipeActions.attach(binding.rvMeds, adapter, new MedSwipeActions.Listener() {
            @Override
            public void onDelete(Medication med) {
                viewModel.deleteMedication(med);
                UiUtils.showCustomSnackbar(binding.getRoot(), requireContext(), getString(R.string.meds_deleted),
                        ContextCompat.getColor(requireContext(), R.color.lumen_ink),
                        ContextCompat.getColor(requireContext(), R.color.lumen_signal),
                        R.drawable.ic_tb_trash, null,
                        v -> viewModel.insertMedication(med));
            }

            @Override
            public void onTake(Medication med, Runnable putBack) {
                takeDose(med, putBack);
            }
        });
    }

    private void startShimmer() {
        if (binding == null) return;
        binding.shimmerMedsContainer.setVisibility(View.VISIBLE);
        binding.rvMeds.setVisibility(View.GONE);
        for (int i = 0; i < binding.shimmerMedsContainer.getChildCount(); i++) {
            View child = binding.shimmerMedsContainer.getChildAt(i);
            if (child instanceof ShimmerFrameLayout) ((ShimmerFrameLayout) child).startShimmer();
        }
    }

    private void stopShimmer() {
        if (binding == null) return;
        for (int i = 0; i < binding.shimmerMedsContainer.getChildCount(); i++) {
            View child = binding.shimmerMedsContainer.getChildAt(i);
            if (child instanceof ShimmerFrameLayout) ((ShimmerFrameLayout) child).stopShimmer();
        }
        // Fades out to show the content (no blink); instant with animations off.
        View skeleton = binding.shimmerMedsContainer;
        if (skeleton.getVisibility() == View.VISIBLE) {
            skeleton.animate().alpha(0f).setDuration(com.vitalflow.app.ui.lumen.Motion.MICRO)
                    .withEndAction(() -> {
                        skeleton.setVisibility(View.GONE);
                        skeleton.setAlpha(1f);
                    }).start();
        }
    }

    // --- The empty state's pill sways a little while the screen is shown (not when animations are off) ---

    @Nullable private android.animation.ObjectAnimator emptySway;

    @Override
    public void onResume() {
        super.onResume();
        if (binding == null || !android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        android.animation.Keyframe[] tip = {android.animation.Keyframe.ofFloat(0f, 0f),
                android.animation.Keyframe.ofFloat(0.12f, -10f), android.animation.Keyframe.ofFloat(0.26f, 8f),
                android.animation.Keyframe.ofFloat(0.38f, -4f), android.animation.Keyframe.ofFloat(0.48f, 0f),
                android.animation.Keyframe.ofFloat(1f, 0f)};
        emptySway = android.animation.ObjectAnimator.ofPropertyValuesHolder(binding.imgEmptyPill,
                android.animation.PropertyValuesHolder.ofKeyframe(com.vitalflow.app.ui.lumen.MotionImageView.ROTATION, tip));
        emptySway.setDuration(2600);
        emptySway.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        emptySway.start();
    }

    @Override
    public void onPause() {
        if (emptySway != null) emptySway.cancel();
        emptySway = null;
        if (binding != null) binding.imgEmptyPill.rest();
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (emptySway != null) emptySway.cancel();
        emptySway = null;
        scan.release();
        binding = null;
    }
}