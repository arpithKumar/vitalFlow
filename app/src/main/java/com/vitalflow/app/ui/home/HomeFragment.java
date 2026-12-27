package com.vitalflow.app.ui.home;

import com.vitalflow.app.utils.Goals;
import com.vitalflow.app.utils.UiUtils;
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
import androidx.fragment.app.Fragment;
import androidx.health.connect.client.PermissionController;
import androidx.lifecycle.ViewModelProvider;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.R;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.repository.DataTransfer;
import com.vitalflow.app.databinding.FragmentHomeBinding;
import com.vitalflow.app.ui.lumen.StatusBarFit;
import com.vitalflow.app.security.AppLockOfferSheet;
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
    com.vitalflow.app.data.people.PeopleRepository people;

    @Inject
    com.vitalflow.app.data.people.CurrentPerson currentPerson;

    @Inject
    DataTransfer dataTransfer;

    @Inject
    com.vitalflow.app.data.account.FocusAreas focusAreas;

    @Inject
    com.vitalflow.app.data.fitness.FitnessRepository fitness;

    @Inject
    com.vitalflow.app.data.fitness.FitnessSettings fitnessSettings;

    @androidx.annotation.Nullable
    private com.vitalflow.app.data.people.Person shownPerson;
    private com.vitalflow.app.data.account.FocusChoice focus = com.vitalflow.app.data.account.FocusChoice.ALL;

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
        Motion.tab(this);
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
                    Toast.makeText(getContext(), DataImportHelper.doneMessage(getContext(), itemsRestored),
                            Toast.LENGTH_LONG).show();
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
        new com.vitalflow.app.ui.people.PeopleRow(this, binding.scrollPeople, binding.chipGroupPeople, people, currentPerson);
        com.vitalflow.app.ui.people.WhoseBanner.bind(getViewLifecycleOwner(), binding.whose, people, currentPerson,
                R.string.whose_home, null);
        people.shown().observe(getViewLifecycleOwner(), shown -> {
            shownPerson = shown.person();
            showWhatsTracked();
        });
        focusAreas.choice().observe(getViewLifecycleOwner(), choice -> {
            focus = choice;
            showWhatsTracked();
        });
        // Workouts this week, for whoever is shown (opens the Fitness tab).
        binding.cardWorkouts.setOnClickListener(v ->
                com.vitalflow.app.ui.main.TabSwitcher.open(this, R.id.fitnessFragment));
        fitness.workouts().observe(getViewLifecycleOwner(), list -> {
            if (binding == null || list == null) return;
            int goal = fitnessSettings.weekGoal();
            int done = com.vitalflow.app.data.fitness.WeekGoal.thisWeek(list, java.time.LocalDate.now(), java.time.ZoneId.systemDefault());
            binding.tvWorkoutsValue.setText(getString(R.string.home_workouts_value, done, goal));
            binding.ringWorkouts.setProgress(Math.min(1f, done / (float) goal));
        });
        viewModel = new ViewModelProvider(this).get(HomeViewModel.class);
        reportViewModel = new ViewModelProvider(this).get(ReportViewModel.class);
        todayKey = DateKeys.today();
        viewModel.setDate(todayKey);
        StatusBarFit.apply(binding.getRoot(), binding.homeContent, binding.statusScrim, binding.homeScroll, binding.swipeRefresh);
        // The end of the page clears the system navigation too (three buttons need more room).
        UiUtils.clearNavigationBar(binding.homeContent);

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
                viewModel.insertDailyHealth(new DailyHealth(todayKey, 0, viewModel.waterGoal(requireContext()), 0, "0h 0m", 0));
                return;
            }
            currentDay = day;
            // Today follows the goal setting, even when its row came from elsewhere (a sync from
            // another phone, a widget tap or Health Connect before the goal was chosen).
            int goal = viewModel.waterGoal(requireContext());
            if (todayKey.equals(day.getDate()) && day.getWaterGoalMl() != goal) {
                write(viewModel.setWaterGoal(requireContext(), todayKey, goal));
            }
            // Phone steps are always yours, whoever is shown.
            if (sensorStepsToday > 0) write(viewModel.yourSteps(requireContext(), todayKey, sensorStepsToday));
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

    /** Today's data of whoever is shown, or null until it has loaded. Changes go through {@link #write}. */
    @Nullable
    DailyHealth today() { return currentDay; }

    /** Opens a page that sits over Home (Steps, Sleep). */
    void openPage(int destinationId) {
        androidx.navigation.NavController nav = androidx.navigation.fragment.NavHostFragment.findNavController(this);
        androidx.navigation.NavDestination here = nav.getCurrentDestination();
        if (here != null && here.getId() == R.id.homeFragment) nav.navigate(destinationId);
    }

    /**
     * Runs one change to a day (water, mood, goal, steps, sleep). Each is a single statement, so
     * changes from widgets, notifications or Health Connect meanwhile are never overwritten.
     */
    void write(io.reactivex.rxjava3.core.Completable change) {
        Context app = requireContext().getApplicationContext();
        disposables.add(change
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
        // Just signed in: offer the app lock once (Settings → App lock changes it later).
        AppLockOfferSheet.showIfDue(requireActivity().getSupportFragmentManager(), requireContext());
        // Used the app before focus areas: ask once what it's for (ticked from what was logged).
        com.vitalflow.app.ui.focus.ChooseFocusSheet.showIfDue(requireActivity().getSupportFragmentManager(), focusAreas);
        // Chose areas before Fitness existed: offer it once.
        com.vitalflow.app.ui.fitness.NewFitnessSheet.showIfDue(requireActivity().getSupportFragmentManager(), focusAreas);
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

    /**
     * Parts of Home that are only ever yours (steps and sleep from this phone, the companion, the
     * streak, the AI tip, food) hide while someone else is shown, and come back as they were.
     * Areas not tracked for the person shown hide too.
     */
    private void showWhatsTracked() {
        if (binding == null) return;
        com.vitalflow.app.data.people.Person shown = shownPerson;
        com.vitalflow.app.data.account.FocusChoice you = focus;
        View[] yours = {binding.tvStreakCount, binding.cardHealthPet, binding.cardWrappedTrigger,
                binding.cardDailyTip, binding.cardNutrition, binding.cardCalorieChart};
        for (View v : yours) hideFor(v, shown != null);
        // Someone else: what isn't tracked for them hides (Settings › Family, or the tabs' banners).
        // You: what isn't one of your focus areas hides (Settings › Focus areas). Logs are kept.
        boolean meds = shown != null ? shown.tracks("Medicines") : you.has(com.vitalflow.app.data.account.FocusChoice.MEDICINES);
        boolean readings = shown != null ? shown.tracks("Readings") : you.has(com.vitalflow.app.data.account.FocusChoice.HEART);
        hideFor(binding.cardHydration, shown != null && !shown.tracks("Water"));
        hideFor(binding.cardMeds, !meds);
        hideFor(binding.cardAdherence, !meds);
        hideFor(binding.cardVitals, !readings);
        hideFor(binding.cardSleep, shown != null || !you.has(com.vitalflow.app.data.account.FocusChoice.SLEEP));
        hideFor(binding.cardSteps, shown != null || !you.has(com.vitalflow.app.data.account.FocusChoice.STEPS));
        // The Fitness tab is there only while Fitness is one of your areas; for someone else, only if tracked.
        boolean fitnessTab = you.has(com.vitalflow.app.data.account.FocusChoice.FITNESS);
        binding.cardWorkouts.setVisibility(fitnessTab && (shown == null || shown.tracks("Fitness")) ? View.VISIBLE : View.GONE);
    }

    /** Hides a part, keeping how it was; shows it again as it was once {@code hide} is false. */
    private static void hideFor(View v, boolean hide) {
        Object kept = v.getTag(R.id.tag_yours_visibility);
        if (hide && kept == null) {
            v.setTag(R.id.tag_yours_visibility, v.getVisibility());
            v.setVisibility(View.GONE);
        } else if (!hide && kept != null) {
            v.setVisibility((Integer) kept);
            v.setTag(R.id.tag_yours_visibility, null);
        }
    }
}
