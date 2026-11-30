package com.vitalflow.app;

import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.biometric.BiometricPrompt;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.splashscreen.SplashScreen;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.google.android.material.badge.BadgeDrawable;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.databinding.ActivityMainBinding;
import com.vitalflow.app.security.AppLock;
import com.vitalflow.app.security.AppLockToggle;
import com.vitalflow.app.security.LockOrientation;
import com.vitalflow.app.security.ScreenLock;
import com.vitalflow.app.ui.chatbot.FloatingChatManager;
import com.vitalflow.app.ui.custom.PermissionBottomSheet;
import com.vitalflow.app.ui.lock.AppLockDialogFragment;
import com.vitalflow.app.ui.profile.ProfileFragment;
import com.vitalflow.app.utils.MedicationWorker;
import com.vitalflow.app.utils.NotificationHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

@AndroidEntryPoint
public class MainActivity extends AppCompatActivity
        implements AppLockDialogFragment.Host, ProfileFragment.Host {

    private ActivityMainBinding binding;
    private int currentTabId = R.id.homeFragment;

    @Inject
    GeminiRepository geminiRepository;
    @Inject
    AppDao appDao;
    @Inject
    AppLock appLock;
    private FloatingChatManager chatManager;
    // The app's only prompt. androidx.biometric keeps one callback per activity, so a second
    // BiometricPrompt anywhere (a fragment included) would receive this one's results.
    private BiometricPrompt lockPrompt;

    private final ActivityResultLauncher<String[]> multiplePermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                // Always create notification channels regardless of outcome
                NotificationHelper.createNotificationChannel(this);

                // Mark every denied permission so we never ask for it again.
                // This prevents the "toast every cold start" loop on devices where
                // shouldShowRequestPermissionRationale() always returns true (e.g. BODY_SENSORS
                // on Samsung / restricted OEMs).
                android.content.SharedPreferences permPrefs =
                        getSharedPreferences("perm_prefs", MODE_PRIVATE);
                android.content.SharedPreferences.Editor editor = permPrefs.edit();
                for (Map.Entry<String, Boolean> entry : result.entrySet()) {
                    if (!entry.getValue()) {
                        // Key: "perm_denied_<permission>" = true → never ask again
                        editor.putBoolean("perm_denied_" + entry.getKey(), true);
                    }
                }
                editor.apply();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SharedPreferences prefs = getSharedPreferences("theme_prefs", MODE_PRIVATE);
        boolean isDarkMode = prefs.getBoolean("is_dark_mode", false);
        AppCompatDelegate.setDefaultNightMode(isDarkMode ?
                AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        if (savedInstanceState == null) {
            checkAndRequestAllPermissions();
        }
        startMedicationScheduler();

        chatManager = new FloatingChatManager(this, geminiRepository);
        binding.getRoot().post(() -> chatManager.attachToActivity());

        // Capture any notification deep-link from cold start
        pendingNavigation = getIntent().getStringExtra(NotificationHelper.EXTRA_NAVIGATE_TO);

        // Created on every onCreate so that a prompt left open across a rotation reports to this activity.
        lockPrompt = createLockPrompt();

        setupNavigation();
        setupOfflineBanner();
    }

    private void setupNavigation() {
        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment);

        NotificationHelper.createNotificationChannel(this);

        if (navHostFragment != null) {
            NavController navController = navHostFragment.getNavController();

            // BottomNavigationView auto-pads itself for the system gesture-navigation bar,
            // which makes sense for a nav pinned flush to the screen edge — but ours already
            // floats clear of it via nav_card's own bottom margin, so that auto-padding just
            // shows up as unwanted empty space below the labels. Consume the insets as a no-op
            // so the view falls back to its own (zero) padding instead.
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(
                    binding.bottomNav, (v, insets) -> insets);

            // Active indicator — teal filled pill behind selected icon (the "elevated" look).
            binding.bottomNav.setItemActiveIndicatorColor(
                    android.content.res.ColorStateList.valueOf(
                            ContextCompat.getColor(this, R.color.primary)));
            // Make the indicator a proper pill shape with generous corner radius.
            binding.bottomNav.setItemActiveIndicatorShapeAppearance(
                    new com.google.android.material.shape.ShapeAppearanceModel.Builder()
                            .setAllCornerSizes(new com.google.android.material.shape.RelativeCornerSize(0.5f))
                            .build());
            // Slightly widen the indicator so it feels like a raised chip, not just a dot.
            binding.bottomNav.setItemActiveIndicatorWidth(
                    (int) (getResources().getDisplayMetrics().density * 72));
            binding.bottomNav.setItemActiveIndicatorHeight(
                    (int) (getResources().getDisplayMetrics().density * 36));

            binding.bottomNav.setOnItemSelectedListener(item -> {
                int destId = item.getItemId();
                if (destId == currentTabId) return false;

                NavOptions.Builder builder = new NavOptions.Builder()
                        .setLaunchSingleTop(true)
                        .setRestoreState(true)
                        .setPopUpTo(navController.getGraph().getStartDestinationId(), false);

                if (getTabIndex(destId) > getTabIndex(currentTabId)) {
                    builder.setEnterAnim(R.anim.slide_in_right)
                            .setExitAnim(R.anim.slide_out_left)
                            .setPopEnterAnim(R.anim.slide_in_left)
                            .setPopExitAnim(R.anim.slide_out_right);
                } else {
                    builder.setEnterAnim(R.anim.slide_in_left)
                            .setExitAnim(R.anim.slide_out_right)
                            .setPopEnterAnim(R.anim.slide_in_right)
                            .setPopExitAnim(R.anim.slide_out_left);
                }

                navController.navigate(destId, null, builder.build());
                currentTabId = destId;
                return true;
            });

            navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
                int id = destination.getId();
                boolean isMainScreen = (id == R.id.homeFragment || id == R.id.medsFragment ||
                        id == R.id.vitalsFragment || id == R.id.periodFragment);

                if (isMainScreen) {
                    showNavBar();
                } else {
                    hideNavBar();
                }

                // Consume any pending deep-link navigation once the user reaches home
                if (id == R.id.homeFragment && pendingNavigation != null) {
                    String nav = pendingNavigation;
                    pendingNavigation = null;
                    binding.getRoot().post(() -> navigateToPending(nav));
                }

                if (isMainScreen) {
                    currentTabId = id;
                    if (binding.bottomNav.getSelectedItemId() != id) {
                        binding.bottomNav.getMenu().findItem(id).setChecked(true);
                    }
                }

                boolean hideChat = (id == R.id.onboardingFragment ||
                        id == R.id.splashFragment ||
                        id == R.id.loginFragment);
                if (chatManager != null) chatManager.setVisibility(!hideChat);

                // Posted: the lock cover is a fragment and must not be added while a navigation runs.
                binding.getRoot().post(this::enforceAppLock);
            });

            // Pending meds badge on the Meds nav tab
            appDao.getAllMedications().observe(this, meds -> {
                int pending = countPendingMedsNow(meds);
                if (pending > 0) {
                    BadgeDrawable badge = binding.bottomNav.getOrCreateBadge(R.id.medsFragment);
                    badge.setNumber(pending);
                    badge.setVisible(true);
                } else {
                    binding.bottomNav.removeBadge(R.id.medsFragment);
                }
            });
        }
    }

    private int countPendingMedsNow(List<Medication> meds) {
        if (meds == null) return 0;
        java.util.Calendar cal = java.util.Calendar.getInstance();
        int hour = cal.get(java.util.Calendar.HOUR_OF_DAY);
        String currentCategory = hour < 12 ? "Morning" : (hour < 17 ? "Afternoon" : "Night");
        String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
                .format(new java.util.Date());
        String currentDayOfWeek = new java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault())
                .format(new java.util.Date());

        int count = 0;
        for (Medication m : meds) {
            // Must be active today
            if (m.getEndDate() != null && !m.getEndDate().equals("Forever")
                    && m.getEndDate().compareTo(today) < 0) continue;
            String days = m.getSelectedDays();
            if (days != null && !days.equals("Everyday") && !days.contains(currentDayOfWeek)) continue;
            // Must match current time category and be PENDING
            if (m.getTimeCategory().equals(currentCategory)
                    && !"TAKEN".equals(m.getStatus())
                    && !"SKIPPED".equals(m.getStatus())) {
                count++;
            }
        }
        return count;
    }

    private void showNavBar() {
        if (binding.navCard.getVisibility() == View.VISIBLE) return;
        binding.navCard.setAlpha(0f);
        binding.navCard.setTranslationY(100f);
        binding.navCard.setVisibility(View.VISIBLE);
        binding.navCard.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(300)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private void hideNavBar() {
        if (binding.navCard.getVisibility() == View.GONE) return;
        binding.navCard.animate()
                .translationY(binding.navCard.getHeight() > 0 ? binding.navCard.getHeight() + 32f : 300f)
                .alpha(0f)
                .setDuration(250)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> binding.navCard.setVisibility(View.GONE))
                .start();
    }

    private void startMedicationScheduler() {
        PeriodicWorkRequest medRequest =
                new PeriodicWorkRequest.Builder(MedicationWorker.class, 15, TimeUnit.MINUTES)
                        .build();
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "MedicationCheck",
                ExistingPeriodicWorkPolicy.KEEP,
                medRequest);
    }

    private void checkAndRequestAllPermissions() {
        // "perm_prefs / permissions_requested" is set to true after the first ask.
        // On subsequent cold starts we only re-request a permission when
        // shouldShowRequestPermissionRationale() is still true — meaning the user denied
        // it once but hasn't permanently dismissed it.  Permanently-denied permissions
        // (BODY_SENSORS on restricted devices, etc.) are silently skipped.
        android.content.SharedPreferences permPrefs =
                getSharedPreferences("perm_prefs", MODE_PRIVATE);
        boolean firstAsk = !permPrefs.getBoolean("permissions_requested", false);

        List<String> permissionsToRequest = new ArrayList<>();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            maybeAdd(permissionsToRequest, Manifest.permission.ACTIVITY_RECOGNITION, firstAsk);
        }

        maybeAdd(permissionsToRequest, Manifest.permission.BODY_SENSORS, firstAsk);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            maybeAdd(permissionsToRequest, Manifest.permission.POST_NOTIFICATIONS, firstAsk);
        } else {
            NotificationHelper.createNotificationChannel(this);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            maybeAdd(permissionsToRequest, Manifest.permission.BLUETOOTH_SCAN, firstAsk);
            maybeAdd(permissionsToRequest, Manifest.permission.BLUETOOTH_CONNECT, firstAsk);
        } else {
            maybeAdd(permissionsToRequest, Manifest.permission.ACCESS_FINE_LOCATION, firstAsk);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            maybeAdd(permissionsToRequest, Manifest.permission.READ_MEDIA_IMAGES, firstAsk);
            maybeAdd(permissionsToRequest, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED, firstAsk);
        } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.TIRAMISU) {
            maybeAdd(permissionsToRequest, Manifest.permission.READ_MEDIA_IMAGES, firstAsk);
        } else {
            maybeAdd(permissionsToRequest, Manifest.permission.READ_EXTERNAL_STORAGE, firstAsk);
        }

        if (!permissionsToRequest.isEmpty()) {
            permPrefs.edit().putBoolean("permissions_requested", true).apply();

            if (firstAsk) {
                // Show the rationale sheet exactly once — on first launch only.
                PermissionBottomSheet sheet = new PermissionBottomSheet();
                final List<String> toRequest = permissionsToRequest;
                sheet.setOnAllowClicked(() ->
                        multiplePermissionLauncher.launch(toRequest.toArray(new String[0])));
                sheet.show(getSupportFragmentManager(), "PermissionSheet");
            } else {
                // Subsequent launches: silently re-request without the sheet.
                // If denied again, maybeAdd() will skip them forever on the next launch.
                multiplePermissionLauncher.launch(
                        permissionsToRequest.toArray(new String[0]));
            }
        }
    }

    /**
     * Adds {@code permission} to {@code list} only if it is not yet granted AND it is still
     * askable (either this is the first-ever ask, or the system says we should show a rationale —
     * which means the user denied once but hasn't ticked "Don't ask again").
     */
    private void maybeAdd(List<String> list, String permission, boolean firstAsk) {
        // Already granted — nothing to do.
        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED)
            return;
        // User previously denied and we recorded it — stop asking forever (avoids the loop on
        // devices like Samsung where shouldShowRequestPermissionRationale always returns true).
        android.content.SharedPreferences permPrefs =
                getSharedPreferences("perm_prefs", MODE_PRIVATE);
        if (permPrefs.getBoolean("perm_denied_" + permission, false)) return;
        // Ask on first launch, or if the system still says we should show a rationale.
        if (firstAsk || ActivityCompat.shouldShowRequestPermissionRationale(this, permission))
            list.add(permission);
    }

    private int getTabIndex(int itemId) {
        if (itemId == R.id.homeFragment) return 0;
        if (itemId == R.id.medsFragment) return 1;
        if (itemId == R.id.vitalsFragment) return 2;
        if (itemId == R.id.periodFragment) return 3;
        return 0;
    }

    // -------------------------------------------------------------------------
    // OFFLINE BANNER
    // -------------------------------------------------------------------------
    // -------------------------------------------------------------------------
    // NOTIFICATION DEEP-LINK ROUTING
    // -------------------------------------------------------------------------
    /** Destination set by an incoming notification intent; consumed once navigation fires. */
    private String pendingNavigation = null;

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String dest = intent.getStringExtra(NotificationHelper.EXTRA_NAVIGATE_TO);
        if (dest != null) navigateToPending(dest);
    }

    /**
     * Navigate to a tab by name if the NavController is already on a main tab
     * (i.e., the user is authenticated and past the splash/login screens).
     */
    private void navigateToPending(String dest) {
        NavHostFragment nhf = (NavHostFragment)
                getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment);
        if (nhf == null) return;
        NavController nc = nhf.getNavController();
        if (nc.getCurrentDestination() == null) return;
        int cur = nc.getCurrentDestination().getId();
        boolean onMainTab = cur == R.id.homeFragment || cur == R.id.medsFragment
                || cur == R.id.vitalsFragment || cur == R.id.periodFragment;
        if (!onMainTab) return;

        switch (dest) {
            case NotificationHelper.DEST_MEDS:
                binding.bottomNav.setSelectedItemId(R.id.medsFragment);
                break;
            case NotificationHelper.DEST_VITALS:
                binding.bottomNav.setSelectedItemId(R.id.vitalsFragment);
                break;
            case NotificationHelper.DEST_PERIOD:
                binding.bottomNav.setSelectedItemId(R.id.periodFragment);
                break;
            case NotificationHelper.DEST_HOME:
            default:
                binding.bottomNav.setSelectedItemId(R.id.homeFragment);
                break;
        }
    }

    // -------------------------------------------------------------------------
    // OFFLINE BANNER
    // -------------------------------------------------------------------------
    private android.net.ConnectivityManager.NetworkCallback networkCallback;

    private void setupOfflineBanner() {
        android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
        if (cm == null) return;

        networkCallback = new android.net.ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@androidx.annotation.NonNull android.net.Network network) {
                runOnUiThread(() -> binding.bannerOffline.setVisibility(View.GONE));
            }
            @Override
            public void onLost(@androidx.annotation.NonNull android.net.Network network) {
                runOnUiThread(() -> binding.bannerOffline.setVisibility(View.VISIBLE));
            }
        };

        android.net.NetworkRequest request = new android.net.NetworkRequest.Builder()
                .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();
        cm.registerNetworkCallback(request, networkCallback);

        // Set initial state
        android.net.Network active = cm.getActiveNetwork();
        android.net.NetworkCapabilities caps = active != null ? cm.getNetworkCapabilities(active) : null;
        boolean online = caps != null && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
        binding.bannerOffline.setVisibility(online ? View.GONE : View.VISIBLE);
    }

    // -------------------------------------------------------------------------
    // APP LOCK (decisions live in security/AppLock)
    // -------------------------------------------------------------------------
    @Override
    protected void onStart() {
        super.onStart();
        appLock.onAppForegrounded();
        updateLockScreen(); // cover the content before it is drawn again
    }

    @Override
    protected void onResume() {
        super.onResume();
        enforceAppLock();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!isChangingConfigurations()) appLock.onAppBackgrounded();
    }

    /** Covers or uncovers the screen, and opens the unlock prompt when it is due. */
    private void enforceAppLock() {
        if (updateLockScreen() && appLock.shouldAutoPrompt()
                && !getSupportFragmentManager().isStateSaved()) {
            showUnlockPrompt();
        }
    }

    /** @return true if the lock cover is needed right now */
    private boolean updateLockScreen() {
        boolean locked = isLockEnabled() && appLock.isLocked() && isOnProtectedScreen();
        if (locked && !ScreenLock.isSet(this)) {
            // No screen lock on the device: there is nothing to unlock with, so do not shut the user out.
            appLock.onUnlocked();
            locked = false;
        }
        AppLockDialogFragment.sync(getSupportFragmentManager(), locked);
        setRequestedOrientation(LockOrientation.forState(locked, appLock.isPromptShowing()));
        return locked;
    }

    private boolean isLockEnabled() {
        return getSharedPreferences("vital_prefs", MODE_PRIVATE).getBoolean("biometric_enabled", false);
    }

    /** Splash, onboarding and login show no personal data, so the lock does not cover them. */
    private boolean isOnProtectedScreen() {
        NavHostFragment nhf = (NavHostFragment)
                getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment);
        if (nhf == null || nhf.getNavController().getCurrentDestination() == null) return false;
        int destId = nhf.getNavController().getCurrentDestination().getId();
        return destId == R.id.homeFragment
                || destId == R.id.medsFragment
                || destId == R.id.vitalsFragment
                || destId == R.id.periodFragment
                || destId == R.id.profileFragment
                || destId == R.id.reportFragment;
    }

    @Override
    public void onUnlockRequested() {
        showUnlockPrompt();
    }

    /** The switch in Settings was flipped. Changing it needs a fingerprint or the screen lock. */
    @Override
    public void onAppLockSwitchRequested(boolean turnOn) {
        switch (AppLockToggle.stepFor(turnOn, ScreenLock.isSet(this))) {
            case CONFIRM_IDENTITY -> {
                appLock.onConfirmationShown(turnOn);
                updateLockScreen(); // upright before the PIN screen opens
                lockPrompt.authenticate(ScreenLock.promptInfo(
                        getString(R.string.app_lock_confirm_title),
                        getString(turnOn ? R.string.app_lock_confirm_on : R.string.app_lock_confirm_off)));
            }
            case APPLY_NOW -> saveLockSetting(turnOn);
            case NEEDS_SCREEN_LOCK ->
                    Toast.makeText(this, R.string.app_lock_needs_screen_lock, Toast.LENGTH_LONG).show();
        }
    }

    private void saveLockSetting(boolean enabled) {
        getSharedPreferences("vital_prefs", MODE_PRIVATE)
                .edit().putBoolean("biometric_enabled", enabled).apply();
        Toast.makeText(this,
                enabled ? R.string.app_lock_enabled : R.string.app_lock_disabled, Toast.LENGTH_SHORT).show();
    }

    private void showUnlockPrompt() {
        appLock.onPromptShown();
        lockPrompt.authenticate(ScreenLock.promptInfo(
                getString(R.string.app_lock_prompt_title),
                getString(R.string.app_lock_prompt_subtitle)));
    }

    private BiometricPrompt createLockPrompt() {
        return new BiometricPrompt(this, new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                Boolean newSetting = appLock.onPromptSucceeded();
                if (newSetting != null) saveLockSetting(newSetting);
                updateLockScreen();
            }

            @Override
            public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                // Cancelled, too many attempts or taken away by the system: stay locked. The cover
                // keeps the content hidden and offers the Unlock button.
                appLock.onPromptDismissed();
                updateLockScreen();
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED
                        && errorCode != BiometricPrompt.ERROR_CANCELED) {
                    Toast.makeText(MainActivity.this, errString, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
        if (cm != null && networkCallback != null) cm.unregisterNetworkCallback(networkCallback);
    }
}