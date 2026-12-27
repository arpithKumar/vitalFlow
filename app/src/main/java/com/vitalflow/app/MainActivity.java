package com.vitalflow.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricPrompt;
import androidx.core.splashscreen.SplashScreen;
import com.vitalflow.app.enums.AppState;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.NavGraph;
import androidx.navigation.NavController;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.vitalflow.app.ai.safety.AiFeedback;
import com.vitalflow.app.data.account.LocalAccountData;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.data.repository.CycleRepository;
import com.vitalflow.app.data.repository.DailyHealthRepository;
import com.vitalflow.app.data.repository.MedicationRepository;
import com.vitalflow.app.data.repository.VitalsRepository;
import com.vitalflow.app.databinding.ActivityMainBinding;
import com.vitalflow.app.security.AppLock;
import com.vitalflow.app.security.AppLockToggle;
import com.vitalflow.app.security.LockOrientation;
import com.vitalflow.app.security.ScreenLock;
import com.vitalflow.app.ui.chatbot.FloatingChatManager;
import com.vitalflow.app.ui.lock.AppLockDialogFragment;
import com.vitalflow.app.ui.main.ConnectionStatusBar;
import com.vitalflow.app.ui.main.FloatingBars;
import com.vitalflow.app.ui.main.MainNavigation;
import com.vitalflow.app.ui.main.TabSwitcher;
import com.vitalflow.app.ui.main.StartupPermissions;
import com.vitalflow.app.ui.profile.ProfileFragment;
import com.vitalflow.app.ui.theme.ThemeMode;
import com.vitalflow.app.utils.NotificationHelper;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/**
 * The single activity: hosts the screens, the floating chat and the app lock. The bottom bar is
 * {@link MainNavigation}, the offline pill {@link ConnectionStatusBar}, and the first-launch
 * permission requests {@link StartupPermissions}. Dark mode and notification categories are set
 * up at app start (VitalFlowApp).
 */
@AndroidEntryPoint
public class MainActivity extends AppCompatActivity
        implements AppLockDialogFragment.Host, ProfileFragment.Host, TabSwitcher, FloatingBars {

    @Inject
    com.vitalflow.app.data.account.FocusAreas focusAreas;
    @Inject
    GeminiRepository geminiRepository;
    @Inject
    AiFeedback aiFeedback;
    @Inject
    MedicationRepository medications;
    @Inject
    DailyHealthRepository days;
    @Inject
    VitalsRepository vitals;
    @Inject
    CycleRepository cycle;
    @Inject
    AppLock appLock;
    @Inject
    LocalAccountData localAccountData;
    @Inject
    com.vitalflow.app.data.people.PeopleRepository people;

    private ActivityMainBinding binding;
    private MainNavigation navigation;
    private FloatingChatManager chatManager;
    private final StartupPermissions permissions = new StartupPermissions(this);
    // The app's only prompt. androidx.biometric keeps one callback per activity, so a second
    // BiometricPrompt anywhere (a fragment included) would receive this one's results.
    private BiometricPrompt lockPrompt;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        ThemeMode.applyOled(this); // after the splash sets the normal theme, before anything is drawn
        super.onCreate(savedInstanceState);
        // Record whose data is on this phone if that is not known yet (see LocalDataOwner).
        FirebaseUser signedIn = FirebaseAuth.getInstance().getCurrentUser();
        localAccountData.adoptOnAppStart(signedIn != null ? signedIn.getUid() : null);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        startAt(AppState.of(
                getSharedPreferences("vital_prefs", MODE_PRIVATE).getBoolean("IS_FIRST_RUN", true),
                signedIn != null));
        if (savedInstanceState == null) permissions.request();

        chatManager = new FloatingChatManager(this, geminiRepository, aiFeedback, days, medications, vitals, cycle);
        binding.getRoot().post(() -> chatManager.attachToActivity());

        // Created on every onCreate so that a prompt left open across a rotation reports to this activity.
        lockPrompt = createLockPrompt();

        navigation = new MainNavigation(this, binding, medications.all(), focusAreas.choice(), this::onScreenChanged);
        binding.aiOrb.setOnClickListener(v -> {
            if (!showAssistantIsYours()) chatManager.open(binding.aiOrb);
        });
        // The dock names whoever is shown ("Add for Mum"); nobody added: as before.
        people.shown().observe(this, shown -> navigation.setShownName(
                shown.person() != null ? shown.person().firstName() : null));
        new ConnectionStatusBar(this, binding.bannerOffline);

        // A notification tapped while the app was closed. If the activity is recreated before
        // Home is reached (rotation on sign-in), the waiting destination comes back from state.
        if (savedInstanceState == null) {
            navigation.openFromNotification(getIntent().getStringExtra(NotificationHelper.EXTRA_NAVIGATE_TO));
        } else {
            navigation.restoreState(savedInstanceState);
        }
    }

    /**
     * Opens the first screen straight away: there is no splash screen of the app's own, only the
     * system's, which stays up until this first screen is drawn. Set on every onCreate; after a
     * recreation the navigation controller restores where the user was.
     */
    private void startAt(AppState state) {
        NavHostFragment host = (NavHostFragment) getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment);
        if (host == null) return;
        NavController controller = host.getNavController();
        NavGraph graph = controller.getNavInflater().inflate(R.navigation.nav_graph);
        graph.setStartDestination(switch (state) {
            case FIRST_RUN -> R.id.onboardingFragment;
            case LOGGED_OUT -> R.id.loginFragment;
            case LOGGED_IN -> R.id.homeFragment;
        });
        controller.setGraph(graph, null);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        navigation.saveState(outState);
    }

    /** A notification tapped while the app was open. */
    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        navigation.openFromNotification(intent.getStringExtra(NotificationHelper.EXTRA_NAVIGATE_TO));
    }

    /** Opens the assistant with a question, as if it had been typed in the chat (Home's voice button). */
    public void askAssistant(String question) {
        if (chatManager != null && !showAssistantIsYours()) chatManager.openAndAsk(binding.aiOrb, question);
    }

    private void onScreenChanged(int destinationId) {
        boolean beforeSignIn = destinationId == R.id.onboardingFragment
                || destinationId == R.id.loginFragment;
        if (chatManager != null) chatManager.setVisibility(!beforeSignIn);
        // Posted: the lock cover is a fragment and must not be added while a navigation runs.
        binding.getRoot().post(this::enforceAppLock);
    }

    // --- App lock (decisions live in security/AppLock) ---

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
        int id = navigation.currentDestinationId();
        return MainNavigation.isTab(id) || id == R.id.profileFragment || id == R.id.reportFragment
                || id == R.id.allReadingsFragment || id == R.id.stepsFragment || id == R.id.sleepFragment;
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
    public void openTab(int tabId) {
        if (navigation != null) navigation.openTab(tabId);
    }

    @Override
    public void openTabAndAct(int tabId, boolean secondary) {
        if (navigation != null) navigation.openTabAndAct(tabId, secondary);
    }

    @Override
    public void showBarsNow() {
        if (navigation != null) navigation.showBarsNow();
    }

    /**
     * While someone else is shown the assistant stays closed (it only helps with your own health) and
     * a sheet says so, with "Switch to you". Returns whether it was shown.
     */
    private boolean showAssistantIsYours() {
        com.vitalflow.app.data.people.Person shown = people.shownNow();
        if (shown == null) return false;
        com.vitalflow.app.ui.people.AssistantYoursSheet.showFor(getSupportFragmentManager(), shown.firstName());
        return true;
    }
}
