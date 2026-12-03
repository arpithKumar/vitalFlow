package com.vitalflow.app.ui.meds;

import java.util.Collections;
import androidx.recyclerview.widget.ConcatAdapter;
import java.time.LocalDate;
import com.vitalflow.app.utils.MedSchedule;
import static androidx.core.content.ContextCompat.getDrawable;

import androidx.core.content.ContextCompat;

import android.annotation.SuppressLint;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.transition.TransitionManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import com.facebook.shimmer.ShimmerFrameLayout;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.databinding.FragmentMedsBinding;
import com.vitalflow.app.ui.privacy.AiConsentSheet;
import com.vitalflow.app.utils.BitmapUtils;
import com.vitalflow.app.utils.FileShareUtils;
import com.vitalflow.app.utils.NotificationHelper;
import com.vitalflow.app.utils.UiUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

@AndroidEntryPoint
public class MedsFragment extends Fragment implements AddMedBottomSheet.OnMedicationAddedListener {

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

    private final CompositeDisposable disposables = new CompositeDisposable();

    private ActivityResultLauncher<Uri> takePictureLauncher;
    private Uri currentPhotoUri;
    private AlertDialog loadingDialog;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        takePictureLauncher = registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
            if (success && currentPhotoUri != null) {
                saveToVaultAndAnalyze(currentPhotoUri);
            }
        });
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
        viewModel = new ViewModelProvider(this).get(MedsViewModel.class);
        geminiRepository = viewModel.getGeminiRepository();

        binding.btnBack.setOnClickListener(v -> Navigation.findNavController(view).popBackStack());
        // The prescription photo goes to Gemini: ask first.
        binding.fabScanMed.setOnClickListener(v -> AiConsentSheet.ensure(getChildFragmentManager(),
                getViewLifecycleOwner(), requireContext(), this::launchCamera));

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

        binding.fabAddMed.setOnClickListener(v ->
                v.animate().scaleX(0.85f).scaleY(0.85f).setDuration(100)
                        .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f)
                                .setDuration(150)
                                .setInterpolator(new android.view.animation.OvershootInterpolator(2f))
                                .withEndAction(() -> showAddSheet(null)).start()).start());

        setupSwipeToDelete();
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
                androidx.core.content.ContextCompat.getColor(requireContext(), R.color.primary));
        binding.swipeRefresh.setOnRefreshListener(() -> {
            androidx.work.OneTimeWorkRequest syncWork =
                    new androidx.work.OneTimeWorkRequest.Builder(
                            com.vitalflow.app.workers.SyncWorker.class).build();
            androidx.work.WorkManager.getInstance(requireContext()).enqueue(syncWork);
            // Re-trigger ViewModel LiveData
            viewModel.getAllMedications().getValue(); // LiveData is already active; Room re-delivers
            binding.swipeRefresh.postDelayed(
                    () -> { if (binding != null) binding.swipeRefresh.setRefreshing(false); },
                    1500);
        });
    }

    private void launchCamera() {
        try {
            File photoFile = FileShareUtils.newScanFile(requireContext(), "scan_");
            currentPhotoUri = FileShareUtils.uriFor(requireContext(), photoFile);
            takePictureLauncher.launch(currentPhotoUri);
        } catch (Exception e) {
            Toast.makeText(getContext(), "Camera error", Toast.LENGTH_SHORT).show();
        }
    }

    private void saveToVaultAndAnalyze(Uri tempUri) {
        showLoadingDialog();
        disposables.add(
                Single.fromCallable(() -> {
                            File vaultFile = new File(requireContext().getFilesDir(), "rx_" + System.currentTimeMillis() + ".jpg");
                            InputStream in = requireContext().getContentResolver().openInputStream(tempUri);
                            FileOutputStream out = new FileOutputStream(vaultFile);
                            byte[] buffer = new byte[1024];
                            int read;
                            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                            in.close();
                            out.close();
                            String finalVaultUri = Uri.fromFile(vaultFile).toString();

                            Bitmap bitmap = BitmapUtils.decodeSampledBitmap(
                                    requireContext().getContentResolver(), tempUri, 800, 800);
                            return new android.util.Pair<>(bitmap, finalVaultUri);
                        })
                        .subscribeOn(Schedulers.io())
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(
                                pair -> {
                                    Bitmap bitmap = pair.first;
                                    String finalVaultUri = pair.second;
                                    geminiRepository.analyzePrescription(bitmap, new GeminiRepository.PrescriptionCallback() {
                                        @Override
                                        public void onSuccess(GeminiRepository.PrescriptionResult result) {
                                            if (getActivity() != null)
                                                getActivity().runOnUiThread(() -> {
                                                    dismissLoadingDialog();
                                                    AddMedBottomSheet sheet = new AddMedBottomSheet();
                                                    sheet.setAutoFillData(result.name, result.dosage, result.type, result.frequency, finalVaultUri);
                                                    sheet.setListener(MedsFragment.this);
                                                    sheet.show(getParentFragmentManager(), "AddMedSheet");
                                                });
                                        }

                                        @Override
                                        public void onError(Throwable t) {
                                            if (getActivity() != null)
                                                getActivity().runOnUiThread(() -> {
                                                    dismissLoadingDialog();
                                                    Toast.makeText(getContext(), "AI couldn't read label", Toast.LENGTH_SHORT).show();
                                                });
                                        }
                                    });
                                },
                                error -> {
                                    dismissLoadingDialog();
                                    Toast.makeText(getContext(), "Processing error", Toast.LENGTH_SHORT).show();
                                }
                        )
        );
    }

    @SuppressLint("InflateParams")
    private void showLoadingDialog() {
        if (loadingDialog == null) {
            loadingDialog = new MaterialAlertDialogBuilder(requireContext())
                    .setView(getLayoutInflater().inflate(R.layout.dialog_loading, null))
                    .setCancelable(false).create();
            if (loadingDialog.getWindow() != null)
                loadingDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        loadingDialog.show();
    }

    private void dismissLoadingDialog() {
        if (loadingDialog != null && loadingDialog.isShowing()) loadingDialog.dismiss();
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

    private void showAddSheet(Medication medToEdit) {
        AddMedBottomSheet sheet = new AddMedBottomSheet();
        if (medToEdit != null) sheet.setMedToEdit(medToEdit);
        sheet.setListener(this);
        sheet.show(getParentFragmentManager(), "AddMedSheet");
    }

    @Override
    public void onMedicationAdded(Medication medication) {
        disposables.add(viewModel.insertMedicationCompletable(medication)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    if (binding == null) return;
                    Toast.makeText(getContext(), "Medication Saved", Toast.LENGTH_SHORT).show();
                    // Reminders are set by MedReminderScheduler when the table changes; on Android 12+
                    // ask once whether they may ring at the exact minute.
                    ExactAlarmSheet.askOnce(getChildFragmentManager(), requireContext());
                }, e -> Log.e("MedsFragment", "Medication not saved", e)));
    }

    private void applyFilters() {
        LocalDate today = LocalDate.now();
        List<Medication> activeMeds = allMeds.stream()
                .filter(m -> MedSchedule.isScheduledOn(m, today))
                .collect(Collectors.toList());

        int checkedId = binding.chipGroupFilters.getCheckedChipId();
        List<Medication> filteredList;

        if (checkedId == R.id.chipMorning) filteredList = filterByTime("Morning", activeMeds);
        else if (checkedId == R.id.chipAfternoon)
            filteredList = filterByTime("Afternoon", activeMeds);
        else if (checkedId == R.id.chipNight) filteredList = filterByTime("Night", activeMeds);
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
                binding.tvEmptyTitle.setText("No medications yet");
                binding.tvEmptySubtitle.setText("Tap + to add your first prescription");
                binding.scrollFilters.setVisibility(View.GONE);
            } else {
                binding.tvEmptyTitle.setText("No medications found");
                binding.tvEmptySubtitle.setText("Try selecting a different time filter");
                binding.scrollFilters.setVisibility(View.VISIBLE);
            }
            binding.layoutEmpty.setVisibility(View.VISIBLE);
            binding.rvMeds.setVisibility(View.GONE);
        } else {
            binding.layoutEmpty.setVisibility(View.GONE);
            binding.scrollFilters.setVisibility(View.VISIBLE);
            binding.rvMeds.setVisibility(View.VISIBLE);
            nothingDueHeader.show(filteredList.isEmpty() ? getString(R.string.meds_nothing_due) : null);
            adapter.updateList(filteredList);
        }
    }

    private List<Medication> filterByTime(String category, List<Medication> source) {
        return source.stream()
                .filter(m -> m.getTimeCategory().equals(category))
                .collect(Collectors.toList());
    }

    private void updateChipVisuals(int activeChipId, int count) {
        TransitionManager.beginDelayedTransition(binding.chipGroupFilters);
        binding.chipAll.setText("All");
        binding.chipMorning.setText("Morning");
        binding.chipAfternoon.setText("Afternoon");
        binding.chipNight.setText("Night");

        Chip activeChip = binding.getRoot().findViewById(activeChipId);
        if (activeChip != null) {
            String base = activeChip.getText().toString().split(" ")[0];
            activeChip.setText(base + " (" + count + ")");
        }
    }

    private void setupRecyclerView() {
        adapter = new MedsAdapter(new MedsAdapter.OnMedClickListener() {
            @Override
            public void onStatusChange(Medication med, String newStatus) {
                String oldStatus = med.getStatus();
                int oldTaken = med.getTimesTakenToday();
                int oldStock = med.getPillsLeft();

                if ("TAKEN".equals(newStatus)) {
                    int current = med.getTimesTakenToday();
                    if (current < med.getFrequencyPerDay()) {
                        med.setTimesTakenToday(current + 1);
                        if (med.getPillsLeft() > 0) med.setPillsLeft(med.getPillsLeft() - 1);
                    }
                } else if ("SKIPPED".equals(newStatus)) {
                    med.setDbStatus("SKIPPED");
                } else if ("PENDING".equals(newStatus)) {
                    int taken = med.getTimesTakenToday();
                    if (taken > 0) {
                        med.setTimesTakenToday(taken - 1);
                        med.setPillsLeft(med.getPillsLeft() + 1);
                    }
                    med.setDbStatus("PENDING");
                }

                viewModel.insertMedication(med);

                // Audit log — record TAKEN or SKIPPED events
                if ("TAKEN".equals(newStatus) || "SKIPPED".equals(newStatus)) {
                    disposables.add(
                        viewModel.getAppDao().insertMedicationHistory(
                                new MedicationHistory(med.getId(), med.getName(), newStatus))
                            .subscribeOn(io.reactivex.rxjava3.schedulers.Schedulers.io())
                            .subscribe(() -> {}, Throwable::printStackTrace));
                }

                // Haptic feedback on TAKEN
                if ("TAKEN".equals(newStatus)) {
                    binding.getRoot().performHapticFeedback(
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                                    ? HapticFeedbackConstants.CONFIRM
                                    : HapticFeedbackConstants.VIRTUAL_KEY);
                }

                // NEW: Use the helper to show success snackbar
                if ("TAKEN".equals(newStatus)) {
                    UiUtils.showCustomSnackbar(binding.getRoot(), requireContext(), "Marked as Taken",
                            ContextCompat.getColor(requireContext(), R.color.primary),
                            ContextCompat.getColor(requireContext(), R.color.text_on_primary_soft),
                            R.drawable.ic_check_circle, binding.fabAddMed,
                            v -> {
                                med.setDbStatus(oldStatus);
                                med.setTimesTakenToday(oldTaken);
                                med.setPillsLeft(oldStock);
                                viewModel.insertMedication(med);
                            });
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

    private void setupSwipeToDelete() {
        ItemTouchHelper.SimpleCallback simpleItemTouchCallback = new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) {
            @Override
            public boolean onMove(@NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder v, @NonNull RecyclerView.ViewHolder t) {
                return false;
            }

            @Override
            public int getSwipeDirs(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                // Only active medications can be swiped (taken / delete); headers and ended ones cannot.
                return viewHolder.getBindingAdapter() == adapter ? super.getSwipeDirs(recyclerView, viewHolder) : 0;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION) return;

                final Medication item = adapter.getItem(position);
                if (item == null) return;

                if (direction == ItemTouchHelper.LEFT) {
                    // --- SWIPE LEFT: Delete ---
                    viewModel.deleteMedication(item);
                    UiUtils.showCustomSnackbar(binding.getRoot(), requireContext(), "Medication deleted",
                            ContextCompat.getColor(requireContext(), R.color.bg_swipe_delete),
                            ContextCompat.getColor(requireContext(), R.color.icon_swipe_delete),
                            android.R.drawable.ic_menu_delete, binding.fabAddMed,
                            v -> viewModel.insertMedication(item));

                } else {
                    // --- SWIPE RIGHT: Mark as Taken ---
                    String oldStatus = item.getStatus();
                    int oldTaken = item.getTimesTakenToday();
                    int oldStock = item.getPillsLeft();

                    int current = item.getTimesTakenToday();
                    if (current < item.getFrequencyPerDay()) {
                        item.setTimesTakenToday(current + 1);
                        if (item.getPillsLeft() > 0) item.setPillsLeft(item.getPillsLeft() - 1);
                    }
                    viewModel.insertMedication(item);
                    disposables.add(
                        viewModel.getAppDao().insertMedicationHistory(
                                new MedicationHistory(item.getId(), item.getName(), "TAKEN"))
                            .subscribeOn(io.reactivex.rxjava3.schedulers.Schedulers.io())
                            .subscribe(() -> {}, Throwable::printStackTrace));

                    binding.getRoot().performHapticFeedback(
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                                    ? HapticFeedbackConstants.CONFIRM
                                    : HapticFeedbackConstants.VIRTUAL_KEY);

                    UiUtils.showCustomSnackbar(binding.getRoot(), requireContext(), "Marked as Taken",
                            ContextCompat.getColor(requireContext(), R.color.primary),
                            ContextCompat.getColor(requireContext(), R.color.text_on_primary_soft),
                            R.drawable.ic_check_circle, binding.fabAddMed,
                            v -> {
                                item.setDbStatus(oldStatus);
                                item.setTimesTakenToday(oldTaken);
                                item.setPillsLeft(oldStock);
                                viewModel.insertMedication(item);
                            });
                }
            }

            @Override
            public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder v, float dX, float dY, int action, boolean isActive) {
                if (action == ItemTouchHelper.ACTION_STATE_SWIPE) {
                    View itemView = v.itemView;

                    if (dX < 0) {
                        // Left swipe — red delete background
                        ColorDrawable bg = new ColorDrawable(ContextCompat.getColor(requireContext(), R.color.bg_swipe_delete));
                        bg.setBounds(itemView.getRight() + (int) dX, itemView.getTop(), itemView.getRight(), itemView.getBottom());
                        bg.draw(c);
                        Drawable icon = getDrawable(requireContext(), R.drawable.ic_trash_can);
                        if (icon != null) {
                            icon.setTint(ContextCompat.getColor(requireContext(), R.color.icon_swipe_delete));
                            int h = itemView.getBottom() - itemView.getTop();
                            int m = (h - icon.getIntrinsicHeight()) / 2;
                            int top = itemView.getTop() + m;
                            int left = itemView.getRight() - m - icon.getIntrinsicWidth();
                            icon.setBounds(left, top, itemView.getRight() - m, top + icon.getIntrinsicHeight());
                            icon.draw(c);
                        }
                    } else if (dX > 0) {
                        // Right swipe — green taken background
                        ColorDrawable bg = new ColorDrawable(ContextCompat.getColor(requireContext(), R.color.med_status_taken));
                        bg.setBounds(itemView.getLeft(), itemView.getTop(), itemView.getLeft() + (int) dX, itemView.getBottom());
                        bg.draw(c);
                        Drawable icon = getDrawable(requireContext(), R.drawable.ic_check_circle);
                        if (icon != null) {
                            icon.setTint(ContextCompat.getColor(requireContext(), R.color.text_on_primary));
                            int h = itemView.getBottom() - itemView.getTop();
                            int m = (h - icon.getIntrinsicHeight()) / 2;
                            int top = itemView.getTop() + m;
                            int left = itemView.getLeft() + m;
                            icon.setBounds(left, top, left + icon.getIntrinsicWidth(), top + icon.getIntrinsicHeight());
                            icon.draw(c);
                        }
                    }
                }
                super.onChildDraw(c, r, v, dX, dY, action, isActive);
            }
        };

        ItemTouchHelper itemTouchHelper = new ItemTouchHelper(simpleItemTouchCallback);
        itemTouchHelper.attachToRecyclerView(binding.rvMeds);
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
        binding.shimmerMedsContainer.setVisibility(View.GONE);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }
}