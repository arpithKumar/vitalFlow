package com.vitalflow.app.ui.home;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.health.connect.client.PermissionController;
import androidx.lifecycle.ViewModelProvider;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.repository.DataTransfer;
import com.vitalflow.app.databinding.FragmentHomeBinding;
import com.vitalflow.app.ui.report.ReportViewModel;
import com.vitalflow.app.utils.DataImportHelper;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.FileShareUtils;
import com.vitalflow.app.utils.HealthConnectManager;
import com.vitalflow.app.utils.WidgetUpdateHelper;
import com.vitalflow.app.workers.SyncWorker;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Home. The screen is made of sections (header, hydration, stats, medicines, nutrition, voice log);
 * this class owns what they share: today's data, the system pickers and launchers, saving the day,
 * the confetti and the loading dialog.
 */
@AndroidEntryPoint
public class HomeFragment extends Fragment implements SensorEventListener {

    @Inject
    DataTransfer dataTransfer;

    private HomeViewModel viewModel;
    private ReportViewModel reportViewModel;
    private FragmentHomeBinding binding;
    private final CompositeDisposable disposables = new CompositeDisposable();

    // Shared state
    @Nullable private DailyHealth currentDay;
    private String todayKey;
    private List<Medication> medications = new ArrayList<>();

    // Sections (exist while the view exists)
    private HeaderSection header;
    private HydrationSection hydration;
    private StatsSection stats;
    private MedsCardSection medsCard;
    private NutritionSection nutrition;
    private VoiceLogSection voiceLog;

    // Step sensor and Health Connect
    private HealthConnectManager healthConnectManager;
    private SensorManager sensorManager;
    private Sensor stepSensor;
    private int sensorStepsToday = 0;

    // System pickers; results are handed to the section that asked
    private ActivityResultLauncher<PickVisualMediaRequest> pickMediaLauncher;
    private ActivityResultLauncher<Uri> takePictureLauncher;
    private Uri currentPhotoUri;
    private ActivityResultLauncher<String> requestStepPermissionLauncher;
    private ActivityResultLauncher<Set<String>> requestHealthConnectLauncher;
    private ActivityResultLauncher<Intent> speechLauncher;
    private ActivityResultLauncher<String[]> documentPickerLauncher;

    private AlertDialog loadingDialog;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        healthConnectManager = new HealthConnectManager(requireContext());
        sensorManager = (SensorManager) requireContext().getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        registerLaunchers();
    }

    private void registerLaunchers() {
        pickMediaLauncher = registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
            if (uri != null && nutrition != null) nutrition.analyzeFood(uri);
        });
        takePictureLauncher = registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
            if (success && currentPhotoUri != null && nutrition != null) nutrition.analyzeFood(currentPhotoUri);
        });
        requestStepPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> { /* the sensor starts on resume */ });
        // Health Connect's own request screen; a generic runtime-permission request does not show it.
        requestHealthConnectLauncher = registerForActivityResult(
                PermissionController.createRequestPermissionResultContract(), granted -> {
                    if (!granted.isEmpty() && stats != null) stats.fetchHealthConnect();
                });
        speechLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (result.getResultCode() != android.app.Activity.RESULT_OK || result.getData() == null) return;
            ArrayList<String> matches = result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty() && voiceLog != null) {
                voiceLog.heard(matches.get(0).toLowerCase(Locale.ROOT));
            }
        });
        documentPickerLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri == null) return;
            showLoading();
            dataTransfer.restore(requireContext(), uri, new DataImportHelper.ImportCallback() {
                @Override
                public void onSuccess(int itemsRestored) {
                    dismissLoading();
                    if (getContext() == null) return;
                    Toast.makeText(getContext(), getResources().getQuantityString(R.plurals.home_restored,
                            itemsRestored, itemsRestored), Toast.LENGTH_LONG).show();
                    WidgetUpdateHelper.updateWidgets(getContext());
                }

                @Override
                public void onError(String error) {
                    dismissLoading();
                    if (getContext() == null) return;
                    new MaterialAlertDialogBuilder(requireContext())
                            .setTitle(R.string.home_restore_failed).setMessage(error)
                            .setPositiveButton(android.R.string.ok, null).show();
                }
            });
        });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(HomeViewModel.class);
        reportViewModel = new ViewModelProvider(this).get(ReportViewModel.class);
        todayKey = DateKeys.today();
        viewModel.setDate(todayKey);
        fitUnderStatusBar();

        header = new HeaderSection(this, binding, reportViewModel);
        hydration = new HydrationSection(this, binding);
        stats = new StatsSection(this, binding, healthConnectManager);
        medsCard = new MedsCardSection(this, binding);
        nutrition = new NutritionSection(this, binding);
        voiceLog = new VoiceLogSection(this, binding);

        stats.checkHealthConnect();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACTIVITY_RECOGNITION)
                != PackageManager.PERMISSION_GRANTED) {
            requestStepPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION);
        }

        startStatsShimmer();
        viewModel.getDailyHealth().observe(getViewLifecycleOwner(), day -> {
            stopStatsShimmer();
            if (day == null) {
                // First open today: make today's row (the observer then shows it).
                int goal = requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE)
                        .getInt("daily_water_goal_ml", 2000);
                viewModel.insertDailyHealth(new DailyHealth(todayKey, 0, goal, 0, "0h 0m", 0));
                return;
            }
            currentDay = day;
            if (sensorStepsToday > day.getStepCount()) {
                day.setStepCount(sensorStepsToday);
                saveDay();
            }
            hydration.show(day);
            stats.show(day);
            header.showTip(day);
        });
        viewModel.getAllMedications().observe(getViewLifecycleOwner(), meds -> {
            medications = meds;
            medsCard.show(meds);
        });
        setupPullToRefresh();
    }

    private void setupPullToRefresh() {
        binding.swipeRefresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.primary));
        binding.swipeRefresh.setOnRefreshListener(() -> {
            com.vitalflow.app.utils.ConnectionNotice.internetNeeded();
            stats.fetchHealthConnect();
            WorkManager.getInstance(requireContext()).enqueue(new OneTimeWorkRequest.Builder(SyncWorker.class).build());
            viewModel.refresh();
            // The spinner stops after a moment; sync continues in the background.
            binding.swipeRefresh.postDelayed(() -> {
                if (binding != null) binding.swipeRefresh.setRefreshing(false);
            }, 1500);
        });
    }

    // --- For the sections ---

    HomeViewModel viewModel() { return viewModel; }
    CompositeDisposable disposables() { return disposables; }
    DataTransfer dataTransfer() { return dataTransfer; }
    HeaderSection header() { return header; }
    HydrationSection hydration() { return hydration; }
    List<Medication> medications() { return medications; }
    String todayKey() { return todayKey; }

    /** Today's data, or null until it has loaded. Sections change it, then call {@link #saveDay}. */
    @Nullable
    DailyHealth today() { return currentDay; }

    void saveDay() {
        if (currentDay == null) return;
        Context app = requireContext().getApplicationContext();
        disposables.add(viewModel.insertDailyHealthCompletable(currentDay)
                .subscribeOn(Schedulers.io())
                .subscribe(() -> WidgetUpdateHelper.updateWidgets(app),
                        e -> AppLog.error("HomeFragment", "Day not saved", e)));
    }

    void celebrate() {
        if (binding == null) return;
        com.airbnb.lottie.LottieAnimationView confetti = binding.lottieCelebration;
        confetti.setVisibility(View.VISIBLE);
        confetti.playAnimation();
        confetti.addAnimatorListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                confetti.setVisibility(View.GONE);
                confetti.removeAnimatorListener(this);
            }
        });
    }

    @android.annotation.SuppressLint("InflateParams")
    void showLoading() {
        if (loadingDialog != null && loadingDialog.isShowing()) return;
        View view = getLayoutInflater().inflate(R.layout.dialog_loading, null);
        loadingDialog = new MaterialAlertDialogBuilder(requireContext()).setView(view).setCancelable(false).create();
        if (loadingDialog.getWindow() != null) {
            loadingDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        loadingDialog.show();
    }

    void dismissLoading() {
        if (loadingDialog != null && loadingDialog.isShowing()) loadingDialog.dismiss();
    }

    /** Opens the phone's camera app, which needs no camera permission from this app. */
    void takeFoodPhoto() {
        try {
            File photo = FileShareUtils.newScanFile(requireContext(), "food_scan_");
            currentPhotoUri = FileShareUtils.uriFor(requireContext(), photo);
            takePictureLauncher.launch(currentPhotoUri);
        } catch (IOException e) {
            Toast.makeText(getContext(), R.string.home_no_camera_file, Toast.LENGTH_SHORT).show();
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(getContext(), R.string.home_no_camera_app, Toast.LENGTH_SHORT).show();
        }
    }

    void pickFoodPhoto() {
        pickMediaLauncher.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
    }

    void recognizeSpeech(Intent intent) {
        try {
            speechLauncher.launch(intent);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(getContext(), R.string.home_voice_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    void requestHealthConnect(Set<String> permissions) {
        requestHealthConnectLauncher.launch(permissions);
    }

    void pickRestoreFile() {
        documentPickerLauncher.launch(new String[]{
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel"});
    }

    // --- Step sensor ---

    @Override
    public void onResume() {
        super.onResume();
        if (stepSensor != null) sensorManager.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_UI);
    }

    @Override
    public void onPause() {
        super.onPause();
        if (stepSensor != null) sensorManager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_STEP_COUNTER || todayKey == null) return;
        // The sensor counts since the last reboot; today's steps are measured from today's first reading.
        float sinceReboot = event.values[0];
        SharedPreferences prefs = requireContext().getSharedPreferences("step_prefs", Context.MODE_PRIVATE);
        float atMidnight = prefs.getFloat("steps_at_midnight", -1);
        if (!prefs.getString("date", "").equals(todayKey) || atMidnight == -1) {
            atMidnight = sinceReboot;
            prefs.edit().putString("date", todayKey).putFloat("steps_at_midnight", atMidnight).apply();
        }
        if (sinceReboot < atMidnight) { // the phone restarted today
            atMidnight = 0;
            prefs.edit().putFloat("steps_at_midnight", 0).apply();
        }
        sensorStepsToday = Math.max(0, (int) (sinceReboot - atMidnight));
        if (stats != null) stats.steps(sensorStepsToday);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    // --- Loading placeholders ---

    private void startStatsShimmer() {
        View root = binding.shimmerHomeContainer.getRoot();
        root.setVisibility(View.VISIBLE);
        if (root instanceof com.facebook.shimmer.ShimmerFrameLayout) {
            ((com.facebook.shimmer.ShimmerFrameLayout) root).startShimmer();
        }
    }

    private void stopStatsShimmer() {
        if (binding == null) return;
        View root = binding.shimmerHomeContainer.getRoot();
        if (root instanceof com.facebook.shimmer.ShimmerFrameLayout) {
            ((com.facebook.shimmer.ShimmerFrameLayout) root).stopShimmer();
        }
        root.setVisibility(View.GONE);
        binding.glanceList.setVisibility(View.VISIBLE);
    }

    /**
     * The page runs up behind the status bar (the waves show there); its content starts below it,
     * and a paper strip fades in behind the clock once the page scrolls, so text never runs under it.
     */
    private void fitUnderStatusBar() {
        int basePadding = binding.homeContent.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            binding.homeContent.setPadding(binding.homeContent.getPaddingLeft(), basePadding + top,
                    binding.homeContent.getPaddingRight(), binding.homeContent.getPaddingBottom());
            ViewGroup.LayoutParams lp = binding.statusScrim.getLayoutParams();
            lp.height = top;
            binding.statusScrim.setLayoutParams(lp);
            binding.swipeRefresh.setProgressViewOffset(false, top, top + binding.swipeRefresh.getProgressViewEndOffset());
            return insets;
        });
        float fadeOver = 24 * getResources().getDisplayMetrics().density;
        binding.homeScroll.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener)
                (sv, x, y, oldX, oldY) -> binding.statusScrim.setAlpha(Math.min(1f, y / fadeOver)));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        for (HomeSection s : new HomeSection[]{header, hydration, stats, medsCard, nutrition, voiceLog}) {
            if (s != null) s.release();
        }
        header = null;
        hydration = null;
        stats = null;
        medsCard = null;
        nutrition = null;
        voiceLog = null;
        dismissLoading();
        binding = null;
    }
}
