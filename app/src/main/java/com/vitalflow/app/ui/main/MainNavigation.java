package com.vitalflow.app.ui.main;

import com.google.android.material.button.MaterialButton;
import androidx.fragment.app.Fragment;
import android.view.animation.OvershootInterpolator;
import android.animation.ValueAnimator;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LiveData;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.badge.BadgeDrawable;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.databinding.ActivityMainBinding;
import com.vitalflow.app.utils.NotificationHelper;
import com.vitalflow.app.utils.PendingDoses;

import java.time.LocalDateTime;
import java.util.List;

/**
 * The Lumen bottom bar and dock on the four main tabs: tab switching with slide direction, the
 * blob and dot that glide to the selected tab, the dock's actions per tab, the AI orb's pulse,
 * notification deep links, and the Meds dot for doses due now.
 */
public final class MainNavigation implements DefaultLifecycleObserver {

    /** Told about every screen change (after the bar and badge are updated). */
    public interface Listener {
        void onScreenChanged(int destinationId);
    }

    private static final long BADGE_REFRESH_MS = 60_000;
    private static final String STATE_PENDING = "pending_destination";
    /** The bar's tabs now (ui/main/BarTabs, from focus areas; one activity, so static). */
    private static int[] tabs = BarTabs.of(com.vitalflow.app.data.account.FocusChoice.ALL);

    private final AppCompatActivity activity;
    private final ActivityMainBinding binding;
    private final Handler handler = new Handler(Looper.getMainLooper());
    @Nullable private NavController navController;
    @Nullable private List<Medication> meds;
    private int currentTab = R.id.homeFragment;
    /** A tab whose dock action runs once it opens (0 = none). */
    private int pendingAction = 0;
    /** The waiting action is the dock's second button (scan) rather than its main one. */
    private boolean pendingSecondary;
    /** First name of the person shown, or null for you. */
    @Nullable
    private String shownName;
    /** A deep link that arrived before the main tabs were reached (cold start); used on reaching Home. */
    @Nullable private String pendingDestination;

    /** The part of the day changes with the clock, so the badge is counted again while visible. */
    private final Runnable refreshBadge = new Runnable() {
        @Override
        public void run() {
            showBadge();
            handler.postDelayed(this, BADGE_REFRESH_MS);
        }
    };

    /** The dock and bar have slid off the bottom while the user scrolls down a tab. */
    private boolean steppedAside;

    public MainNavigation(AppCompatActivity activity, ActivityMainBinding binding,
                          LiveData<List<Medication>> medications,
                          LiveData<com.vitalflow.app.data.account.FocusChoice> focus, Listener listener) {
        this.activity = activity;
        this.binding = binding;
        NavHostFragment host = (NavHostFragment) activity.getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment);
        if (host == null) return;
        navController = host.getNavController();
        // A tab opened with its action waiting (openTabAndAct): run it once the screen is ready.
        host.getChildFragmentManager().registerFragmentLifecycleCallbacks(
                new androidx.fragment.app.FragmentManager.FragmentLifecycleCallbacks() {
                    @Override
                    public void onFragmentResumed(@NonNull androidx.fragment.app.FragmentManager fm, @NonNull Fragment f) {
                        if (pendingAction != 0 && f instanceof DockActions && currentDestinationId() == pendingAction) {
                            pendingAction = 0;
                            View view = f.getView();
                            DockActions screen = (DockActions) f;
                            boolean secondary = pendingSecondary;
                            if (view != null) view.post(() -> act(screen, secondary));
                        }
                    }
                }, false);
        styleBar();
        binding.screenFrame.setListener(this::onScreenScrolled);
        binding.bottomNav.setOnItemSelectedListener(item -> selectTab(item.getItemId()));
        navController.addOnDestinationChangedListener((controller, destination, args) -> {
            int id = destination.getId();
            boolean onTab = isTab(id);
            stepAside(false);
            if (onTab) showBar();
            else hideBar();
            if (onTab) {
                currentTab = id;
                if (binding.bottomNav.getSelectedItemId() != id) binding.bottomNav.getMenu().findItem(id).setChecked(true);
                showDock(id);
                binding.bottomNav.post(() -> moveIndicator(id));
                showBadge();
            }
            if (id == R.id.homeFragment && pendingDestination != null) openWhenHomeSettles(controller);
            listener.onScreenChanged(id);
        });
        binding.btnDockPrimary.setOnClickListener(v -> {
            DockActions screen = currentScreen();
            if (screen != null) screen.onDockPrimary();
        });
        binding.btnDockSecondary.setOnClickListener(v -> {
            DockActions screen = currentScreen();
            if (screen != null) screen.onDockSecondary();
        });
        medications.observe(activity, list -> {
            meds = list;
            showBadge();
        });
        focus.observe(activity, this::applyFocus);
        activity.getLifecycle().addObserver(this);
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        handler.removeCallbacks(refreshBadge);
        refreshBadge.run();
        binding.aiOrbPulse.start(); // the AI orb's halo breathes while the app is in view
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        handler.removeCallbacks(refreshBadge);
        binding.aiOrbPulse.stop();
    }

    /** Keeps a deep link that is still waiting for Home across the activity being recreated. */
    public void saveState(android.os.Bundle out) {
        if (pendingDestination != null) out.putString(STATE_PENDING, pendingDestination);
    }

    public void restoreState(@Nullable android.os.Bundle state) {
        if (state != null && pendingDestination == null) pendingDestination = state.getString(STATE_PENDING);
    }

    /** The current screen's id, or 0 before navigation has started. */
    public int currentDestinationId() {
        return navController != null && navController.getCurrentDestination() != null
                ? navController.getCurrentDestination().getId() : 0;
    }

    /**
     * Opens the tab a notification points to ({@link NotificationHelper#DEST_HOME} etc.). Before
     * sign-in (login, onboarding) it is kept and opened on reaching Home; on a cold start straight
     * into Home it waits until Home has settled.
     */
    public void openFromNotification(@Nullable String destination) {
        if (destination == null) return;
        int current = currentDestinationId();
        boolean beforeSignIn = current == 0
                || current == R.id.loginFragment || current == R.id.onboardingFragment;
        if (beforeSignIn) {
            pendingDestination = destination;
        } else if (current == R.id.homeFragment && navController != null && !homeSettled()) {
            pendingDestination = destination;
            openWhenHomeSettles(navController);
        } else {
            open(destination);
        }
    }

    private boolean homeSettled() {
        NavBackStackEntry home = navController != null ? navController.getCurrentBackStackEntry() : null;
        return home != null && home.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED);
    }

    /**
     * Opens the waiting deep link once Home has fully arrived (its back-stack entry is resumed only
     * after any transition into Home ends). Navigating during that transition could leave Home
     * showing. The link is kept until then, so a recreation in between does not lose it.
     */
    private void openWhenHomeSettles(NavController controller) {
        NavBackStackEntry home = controller.getCurrentBackStackEntry();
        if (home == null) return;
        home.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onResume(@NonNull LifecycleOwner owner) {
                owner.getLifecycle().removeObserver(this);
                String dest = pendingDestination;
                pendingDestination = null;
                // Not if the user already went somewhere else meanwhile.
                if (dest != null && currentDestinationId() == R.id.homeFragment) open(dest);
            }
        });
    }

    /**
     * Opens a tab and then a dock action: the main one ("Add Mum's first medicine") or, with
     * {@code secondary}, the second one ("Scan Mum's prescription").
     */
    public void openTabAndAct(int tabId, boolean secondary) {
        if (!isTab(tabId)) return;
        if (currentDestinationId() == tabId) {
            DockActions screen = currentScreen();
            if (screen != null) act(screen, secondary);
            return;
        }
        pendingAction = tabId;
        pendingSecondary = secondary;
        openTab(tabId);
    }

    private static void act(DockActions screen, boolean secondary) {
        if (secondary) screen.onDockSecondary();
        else screen.onDockPrimary();
    }

    /** Whose data is shown ({@code null} = you), for the dock's labels ("Add for Mum"). */
    public void setShownName(@Nullable String firstName) {
        shownName = firstName;
        if (isTab(currentTab)) showDock(currentTab);
    }

    public void openTab(int tabId) {
        if (!isTab(tabId)) return;
        // Already that tab, but a screen opened from it is showing (Settings → Report from Home):
        // go back to the tab itself. Selecting the selected tab would do nothing.
        if (tabId == currentTab && navController != null && currentDestinationId() != tabId) {
            navController.popBackStack(tabId, false);
            return;
        }
        binding.bottomNav.setSelectedItemId(tabId);
    }

    private void open(String destination) {
        switch (destination) {
            case NotificationHelper.DEST_MEDS -> binding.bottomNav.setSelectedItemId(R.id.medsFragment);
            case NotificationHelper.DEST_VITALS -> binding.bottomNav.setSelectedItemId(R.id.vitalsFragment);
            case NotificationHelper.DEST_FITNESS -> {
                if (isTab(R.id.fitnessFragment)) {
                    binding.bottomNav.setSelectedItemId(R.id.fitnessFragment);
                } else {
                    binding.bottomNav.setSelectedItemId(R.id.homeFragment);
                    if (navController != null && currentDestinationId() != R.id.focusAreasFragment) {
                        navController.navigate(R.id.focusAreasFragment);
                    }
                }
            }
            case NotificationHelper.DEST_WORKOUT -> {
                // The Fitness tab opens the workout that is going (FitnessFragment.openGoingWorkout).
                com.vitalflow.app.ui.fitness.FitnessFragment.openGoingWorkout();
                if (currentDestinationId() == R.id.workoutFragment) break;
                binding.bottomNav.setSelectedItemId(isTab(R.id.fitnessFragment) ? R.id.fitnessFragment : R.id.homeFragment);
            }
            case NotificationHelper.DEST_PERIOD -> {
                if (isTab(R.id.periodFragment)) {
                    binding.bottomNav.setSelectedItemId(R.id.periodFragment);
                } else {
                    // Cycle is turned off: open Focus areas (never a dead end), over Home.
                    binding.bottomNav.setSelectedItemId(R.id.homeFragment);
                    if (navController != null && currentDestinationId() != R.id.focusAreasFragment) {
                        navController.navigate(R.id.focusAreasFragment);
                    }
                }
            }
            case NotificationHelper.DEST_REPORT -> {
                if (reportIsTab()) {
                    binding.bottomNav.setSelectedItemId(R.id.reportFragment);
                    return;
                }
                // Report sits over Home, as when it's opened from Home or Settings.
                binding.bottomNav.setSelectedItemId(R.id.homeFragment);
                if (navController != null && currentDestinationId() != R.id.reportFragment) {
                    navController.navigate(R.id.reportFragment);
                }
            }
            case NotificationHelper.DEST_SLEEP -> {
                // Sleep sits over Home, with the Log sleep sheet open.
                binding.bottomNav.setSelectedItemId(R.id.homeFragment);
                if (navController != null && currentDestinationId() != R.id.sleepFragment) {
                    android.os.Bundle args = new android.os.Bundle();
                    args.putBoolean(com.vitalflow.app.ui.sleep.SleepFragment.ARG_LOG, true);
                    navController.navigate(R.id.sleepFragment, args);
                }
            }
            case NotificationHelper.DEST_MEDICAL_ID -> {
                // The Medical ID page sits over Home, like Settings.
                binding.bottomNav.setSelectedItemId(R.id.homeFragment);
                if (navController != null && currentDestinationId() != R.id.medicalIdFragment) {
                    navController.navigate(R.id.medicalIdFragment);
                }
            }
            case NotificationHelper.DEST_FOCUS -> {
                binding.bottomNav.setSelectedItemId(R.id.homeFragment);
                if (navController != null && currentDestinationId() != R.id.focusAreasFragment) {
                    navController.navigate(R.id.focusAreasFragment);
                }
            }
            default -> binding.bottomNav.setSelectedItemId(R.id.homeFragment);
        }
    }

    private boolean selectTab(int destId) {
        if (navController == null || destId == currentTab) return false;
        NavOptions.Builder options = new NavOptions.Builder()
                .setLaunchSingleTop(true)
                .setRestoreState(true)
                // Home is the base of the four tabs whichever screen the app started on
                // (onboarding and sign-in are gone from the back stack by then).
                .setPopUpTo(R.id.homeFragment, false);
        // Tabs fade through (their transitions are set in each tab: ui/lumen/Motion.tab).
        navController.navigate(destId, null, options.build());
        currentTab = destId;
        return true;
    }

    /**
     * A coral dot on Meds when doses are due now (hidden while Meds is open, as in the design).
     * The count is spoken by screen readers ("2 doses due now").
     */
    private void showBadge() {
        int pending = PendingDoses.countNow(meds, LocalDateTime.now());
        if (pending > 0 && currentTab != R.id.medsFragment) {
            BadgeDrawable badge = binding.bottomNav.getOrCreateBadge(R.id.medsFragment);
            badge.clearNumber();
            badge.setBackgroundColor(ContextCompat.getColor(activity, R.color.lumen_signal));
            badge.setContentDescriptionNumberless(activity.getResources()
                    .getQuantityString(R.plurals.nav_meds_due, pending, pending));
            badge.setVisible(true);
        } else {
            binding.bottomNav.removeBadge(R.id.medsFragment);
        }
    }

    /** The dock's actions for this tab (the AI orb is always there). */
    private void showDock(int tabId) {
        MaterialButton primary = binding.btnDockPrimary;
        MaterialButton secondary = binding.btnDockSecondary;
        primary.setVisibility(View.VISIBLE);
        secondary.setVisibility(View.GONE);
        if (tabId == R.id.medsFragment) {
            if (shownName != null) primary.setText(activity.getString(R.string.meds_add_for, shownName));
            else primary.setText(R.string.dock_add_medication);
            secondary.setIconResource(R.drawable.ic_tb_camera);
            secondary.setContentDescription(activity.getString(R.string.dock_scan_prescription));
            secondary.setVisibility(View.VISIBLE);
        } else if (tabId == R.id.vitalsFragment) {
            primary.setText(R.string.dock_log_vitals);
        } else if (tabId == R.id.periodFragment) {
            primary.setText(R.string.dock_log_symptoms);
        } else if (tabId == R.id.fitnessFragment) {
            primary.setText(R.string.dock_start_workout);
        } else if (tabId == R.id.reportFragment) {
            primary.setVisibility(View.GONE); // the report has its own buttons
        } else {
            primary.setVisibility(View.GONE); // Home: only the AI orb
        }
    }

    @Nullable
    private DockActions currentScreen() {
        NavHostFragment host = (NavHostFragment) activity.getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment);
        if (host == null) return null;
        Fragment screen = host.getChildFragmentManager().getPrimaryNavigationFragment();
        return screen instanceof DockActions ? (DockActions) screen : null;
    }

    /** The blob and the dot glide to the selected tab (a slight overshoot, like a spring). */
    private void moveIndicator(int tabId) {
        View item = binding.bottomNav.findViewById(tabId);
        if (item == null || item.getWidth() == 0) return;
        int[] at = new int[2];
        int[] track = new int[2];
        item.getLocationInWindow(at);
        binding.navTrack.getLocationInWindow(track);
        float center = at[0] - track[0] + item.getWidth() / 2f;
        float blobX = center - binding.navBlob.getLeft() - binding.navBlob.getWidth() / 2f;
        float dotX = center - binding.navDot.getLeft() - binding.navDot.getWidth() / 2f;
        boolean first = binding.navBlob.getTag() == null;
        binding.navBlob.setTag(Boolean.TRUE);
        if (first || !ValueAnimator.areAnimatorsEnabled()) {
            binding.navBlob.setTranslationX(blobX);
            binding.navDot.setTranslationX(dotX);
            return;
        }
        binding.navBlob.animate().translationX(blobX).setDuration(360)
                .setInterpolator(new OvershootInterpolator(1.1f)).start();
        binding.navDot.animate().translationX(dotX).setDuration(360)
                .setInterpolator(new OvershootInterpolator(1.1f)).start();
    }

    /**
     * The dock and bar float over the screen: scrolling down slides them off the bottom so the
     * page has the whole height; scrolling up, or reaching the end of the page, brings them back.
     * They stay put for TalkBack users, who move by focus rather than by sight.
     */
    private void onScreenScrolled(int dy, boolean atEnd) {
        if (!isTab(currentDestinationId()) || binding.navCard.getVisibility() != View.VISIBLE) return;
        AccessibilityManager a11y = ContextCompat.getSystemService(activity, AccessibilityManager.class);
        if (a11y != null && a11y.isTouchExplorationEnabled()) return;
        if (atEnd || dy < 0) stepAside(false);
        else if (dy > 0) stepAside(true);
    }

    /** The dock and bar back on screen at once, e.g. before an Undo message is shown. */
    public void showBarsNow() {
        steppedAside = false;
        for (View v : new View[]{binding.dock, binding.navCard}) {
            v.animate().cancel();
            if (v.getVisibility() == View.VISIBLE) v.setTranslationY(0f);
        }
    }

    private void stepAside(boolean aside) {
        if (aside == steppedAside) return;
        steppedAside = aside;
        // Far enough that the dock, the higher of the two, is fully off screen.
        float distance = aside ? binding.getRoot().getHeight() - binding.dock.getTop() : 0f;
        for (View v : new View[]{binding.dock, binding.navCard}) {
            v.animate().translationY(distance).setDuration(aside ? 200 : 260)
                    .setInterpolator(aside ? new AccelerateInterpolator() : new DecelerateInterpolator())
                    .start();
        }
    }

    private void styleBar() {
        // The bar sits above the system navigation (gesture handle or buttons), plus its own gap.
        int gap = activity.getResources().getDimensionPixelSize(R.dimen.nav_bar_gap);
        ViewCompat.setOnApplyWindowInsetsListener(binding.navCard, (v, insets) -> {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            int bottom = gap + insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            if (lp.bottomMargin != bottom) {
                lp.bottomMargin = bottom;
                v.setLayoutParams(lp);
            }
            return insets;
        });
        // nav_card's margin (set above) already clears the system navigation, so the padding
        // BottomNavigationView adds for it would only show as empty space.
        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomNav, (v, insets) -> insets);
        // The blob and dot are drawn by navTrack; the component's own indicator stays off.
        binding.bottomNav.setItemActiveIndicatorEnabled(false);
    }

    private void showBar() {
        View bar = binding.navCard;
        binding.dock.setVisibility(View.VISIBLE);
        if (bar.getVisibility() == View.VISIBLE) return;
        bar.setAlpha(0f);
        bar.setTranslationY(100f);
        bar.setVisibility(View.VISIBLE);
        bar.animate().translationY(0f).alpha(1f).setDuration(300)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void hideBar() {
        View bar = binding.navCard;
        binding.dock.setVisibility(View.GONE);
        if (bar.getVisibility() == View.GONE) return;
        bar.animate()
                .translationY(bar.getHeight() > 0 ? bar.getHeight() + 32f : 300f)
                .alpha(0f).setDuration(250)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> bar.setVisibility(View.GONE))
                .start();
    }

    /** The last tabs follow focus areas (BarTabs): Cycle and/or Fitness, or the Health report. */
    private void applyFocus(com.vitalflow.app.data.account.FocusChoice choice) {
        tabs = BarTabs.of(choice);
        for (int id : new int[]{R.id.periodFragment, R.id.fitnessFragment, R.id.reportFragment}) {
            binding.bottomNav.getMenu().findItem(id).setVisible(isTab(id));
        }
        int id = currentDestinationId();
        if (isTab(id)) {
            currentTab = id;
            binding.bottomNav.getMenu().findItem(id).setChecked(true);
            showBar();
            showDock(id);
            binding.bottomNav.post(() -> moveIndicator(id));
        }
    }

    /** True while the Health report is a tab (neither Cycle nor Fitness is a focus area). */
    public static boolean reportIsTab() {
        return isTab(R.id.reportFragment);
    }

    public static boolean isTab(int destinationId) {
        return tabIndex(destinationId) >= 0;
    }

    private static int tabIndex(int destinationId) {
        for (int i = 0; i < tabs.length; i++) {
            if (tabs[i] == destinationId) return i;
        }
        return -1;
    }
}
