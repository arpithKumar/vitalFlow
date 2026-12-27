package com.vitalflow.app.ui.home;

import com.vitalflow.app.ui.profile.ProfileFragment;
import com.vitalflow.app.data.account.ProfilePhoto;
import androidx.annotation.Nullable;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.view.ViewCompat;
import android.os.Bundle;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.widget.Toast;

import androidx.navigation.Navigation;

import com.bumptech.glide.Glide;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.databinding.FragmentHomeBinding;
import com.vitalflow.app.privacy.AiConsent;
import com.vitalflow.app.ui.privacy.AiConsentSheet;
import com.vitalflow.app.ui.main.TabSwitcher;
import com.vitalflow.app.ui.report.ReportViewModel;
import com.vitalflow.app.ui.story.WrappedDialogFragment;
import com.vitalflow.app.utils.ExportDelivery;
import com.vitalflow.app.utils.DateKeys;
import com.vitalflow.app.utils.InsightEngine;
import com.vitalflow.app.utils.NotificationHelper;
import com.vitalflow.app.utils.PdfReportManager;
import com.vitalflow.app.utils.SecurePrefsHelper;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** The top of Home: name and photo, greeting, streak, the menu, the monthly recap and the daily tip. */
final class HeaderSection extends HomeSection {

    private final ReportViewModel reports;

    HeaderSection(HomeFragment host, FragmentHomeBinding binding, ReportViewModel reports) {
        super(host, binding);
        this.reports = reports;
        loadUser();
        showGreeting();
        showStreak();
        hintProfileOnce();
        setupMenu();

        binding.avatarFrame.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_home_to_profile));
        // A long press goes straight to changing the photo.
        binding.avatarFrame.setOnLongClickListener(v -> {
            Bundle args = new Bundle();
            args.putBoolean(ProfileFragment.ARG_OPEN_PHOTO_MENU, true);
            Navigation.findNavController(v).navigate(R.id.action_home_to_profile, args);
            return true;
        });
        ViewCompat.replaceAccessibilityAction(binding.avatarFrame,
                AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_LONG_CLICK,
                requireContext().getString(R.string.photo_change), null);
        // Shortcuts to the other tabs: the next dose and today's doses open Meds, heart rate Vitals.
        binding.cardMeds.setOnClickListener(v -> TabSwitcher.open(host, R.id.medsFragment));
        binding.cardAdherence.setOnClickListener(v -> TabSwitcher.open(host, R.id.medsFragment));
        binding.cardVitals.setOnClickListener(v -> TabSwitcher.open(host, R.id.vitalsFragment));

        if (Calendar.getInstance().get(Calendar.DAY_OF_MONTH) <= 3) {
            binding.cardWrappedTrigger.setVisibility(View.VISIBLE);
            binding.cardWrappedTrigger.setOnClickListener(v ->
                    new WrappedDialogFragment().show(getParentFragmentManager(), "Wrapped"));
        }
    }

    /** First name and photo; without a photo, the name's first letter on a violet disc. */
    private void loadUser() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || binding == null) return;
        // The account's name, else the name given during onboarding.
        String name = user.getDisplayName();
        if (name == null || name.trim().isEmpty()) name = prefs().getString("onboard_name", "");
        if (name != null && !name.trim().isEmpty()) binding.tvUserName.setText(name.trim().split("\\s+")[0]);
        String initialFrom = name != null && !name.trim().isEmpty() ? name.trim() : user.getEmail();
        binding.tvAvatarInitial.setText(initialFrom != null && !initialFrom.isEmpty()
                ? initialFrom.substring(0, 1).toUpperCase(Locale.getDefault()) : "");
        ProfilePhoto.show(requireContext(), binding.imgProfile, binding.tvAvatarInitial);
    }

    private void showGreeting() {
        switch (Greeting.forHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))) {
            case MORNING:
                greet(R.string.home_greeting_morning, R.drawable.ic_tb_sunrise);
                break;
            case AFTERNOON:
                greet(R.string.home_greeting_afternoon, R.drawable.ic_tb_sun);
                break;
            default:
                greet(R.string.home_greeting_evening, R.drawable.ic_tb_moon_stars);
                break;
        }
    }

    private void greet(int text, int icon) {
        binding.tvGreeting.setText(text);
        binding.tvGreeting.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
    }

    // --- Streak ---

    private SharedPreferences prefs() {
        return requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
    }

    private void showStreak() {
        if (binding == null) return;
        int shown = Streak.shown(prefs().getString("last_streak_date", ""), prefs().getInt("streak_count", 0), LocalDate.now());
        binding.tvStreakCount.setText(shown == 0
                ? requireContext().getString(R.string.home_streak_start)
                : requireContext().getResources().getQuantityString(R.plurals.home_streak, shown, shown));
    }

    /** The water goal was reached: today's streak is earned (once), with a milestone celebration. */
    void earnStreak() {
        int next = Streak.earned(prefs().getString("last_streak_date", ""), prefs().getInt("streak_count", 0), LocalDate.now());
        if (next == Streak.ALREADY_TODAY) return;
        prefs().edit().putString("last_streak_date", DateKeys.today()).putInt("streak_count", next).apply();
        showStreak();
        if (Streak.isMilestone(next)) {
            host.celebrate();
            NotificationHelper.sendStreakMilestoneNotification(requireContext(), next);
        }
    }

    private void hintProfileOnce() {
        SharedPreferences prefs = host.requireActivity().getPreferences(Context.MODE_PRIVATE);
        if (prefs.getBoolean("is_first_time_menu_hint_shown", false)) return;
        prefs.edit().putBoolean("is_first_time_menu_hint_shown", true).apply();
        // A few gentle pulses on the first visit point out where Settings are; it then stops.
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(binding.avatarFrame, "scaleX", 1.0f, 1.08f, 1.0f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(binding.avatarFrame, "scaleY", 1.0f, 1.08f, 1.0f);
        for (ObjectAnimator a : new ObjectAnimator[]{scaleX, scaleY}) {
            a.setDuration(1600);
            a.setRepeatCount(2);
            a.setRepeatMode(ObjectAnimator.RESTART);
        }
        AnimatorSet set = new AnimatorSet();
        set.playTogether(scaleX, scaleY);
        set.setStartDelay(500);
        set.start();
    }

    // --- Menu: PDF, Excel, share with caregiver, restore ---

    private void setupMenu() {
        binding.btnMoreMenu.setOnClickListener(v -> {
            HomeMenuBottomSheet sheet = new HomeMenuBottomSheet();
            sheet.setMenuClickListener(new HomeMenuBottomSheet.MenuClickListener() {
                @Override
                public void onExportPdfClicked() {
                    Toast.makeText(getContext(), R.string.home_pdf_gathering, Toast.LENGTH_SHORT).show();
                    NotificationHelper.showDownloadProgress(requireContext());
                    reports.generateFullReport();
                }

                @Override
                public void onExportExcelClicked() {
                    if (prefs().getBoolean("is_pro_member", false)) {
                        Toast.makeText(getContext(), R.string.home_excel_generating, Toast.LENGTH_SHORT).show();
                        host.dataTransfer().export(requireContext());
                    } else {
                        showUpgradeDialog();
                    }
                }

                @Override
                public void onShareClicked() {
                    shareWithCaregiver();
                }

                @Override
                public void onRestoreClicked() {
                    new MaterialAlertDialogBuilder(requireContext())
                            .setTitle(R.string.home_restore_title)
                            .setMessage(R.string.home_restore_message)
                            .setPositiveButton(R.string.home_restore_choose, (dialog, which) -> host.pickRestoreFile())
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                }
            });
            sheet.show(getChildFragmentManager(), "HomeMenuSheet");
        });

        // Both are delivered again to every new view (back from another screen, rotation).
        reports.getReportData().observe(getViewLifecycleOwner(), report -> {
            if (!reports.claimForExport(report)) return;
            Uri pdf = PdfReportManager.createReport(requireContext(), report);
            if (pdf != null) ExportDelivery.deliver(requireContext(), pdf, ExportDelivery.Kind.PDF);
            else Toast.makeText(getContext(), R.string.home_pdf_failed, Toast.LENGTH_SHORT).show();
        });
        reports.getErrorState().observe(getViewLifecycleOwner(), error -> {
            if (reports.claimError(error)) Toast.makeText(getContext(), error, Toast.LENGTH_LONG).show();
        });
    }

    private void showUpgradeDialog() {
        Context c = requireContext();
        String[] features = {
                c.getString(R.string.home_pro_excel),
                c.getString(R.string.home_pro_backup),
                c.getString(R.string.home_pro_ai),
                c.getString(R.string.home_pro_history),
                c.getString(R.string.home_pro_ads)
        };
        new MaterialAlertDialogBuilder(c)
                .setTitle(R.string.home_pro_title)
                .setItems(features, null)
                .setPositiveButton(R.string.home_pro_subscribe, (dialog, which) -> {
                    // Mock purchase (no billing yet).
                    prefs().edit().putBoolean("is_pro_member", true).apply();
                    host.celebrate();
                    Toast.makeText(getContext(), R.string.home_pro_welcome, Toast.LENGTH_LONG).show();
                })
                .setNegativeButton(R.string.home_pro_later, (dialog, which) -> dialog.dismiss())
                .show();
    }

    private void shareWithCaregiver() {
        host.showLoading();
        disposables.add(Single.zip(viewModel.getLastSevenDaysSync(), viewModel.getAllMedicationsSync(),
                        (history, meds) -> {
                            DailyHealth day = host.today();
                            return CaregiverSummary.text(history, meds, day != null ? day.getSleepDuration() : null,
                                    new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(new Date()));
                        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(text -> {
                    host.dismissLoading();
                    Intent send = new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, text).setType("text/plain");
                    host.startActivity(Intent.createChooser(send, requireContext().getString(R.string.home_share_title)));
                }, e -> {
                    host.dismissLoading();
                    if (getContext() != null) Toast.makeText(getContext(), R.string.home_share_failed, Toast.LENGTH_SHORT).show();
                }));
    }

    // --- Daily tip ---

    /**
     * Today's tip: the AI tip when AI is on (fetched once a day and kept), otherwise the app's own
     * tip from the last week. One source per day, so the text no longer flips between the two.
     */
    /** The day an AI tip was asked for and has not arrived yet (or failed), so it is asked once. */
    @Nullable
    private String tipRequestedFor;
    /** The day asking for an AI tip failed; the app's own tip is shown for the rest of it. */
    @Nullable
    private String tipFailedFor;

    void showTip(DailyHealth day) {
        if (binding == null) return;
        Context context = requireContext();
        String key = SecurePrefsHelper.getGeminiKey(context);
        boolean hasKey = key != null && !key.isEmpty();
        // Ask once, if a key is set and the user has not decided yet; the tip follows the answer.
        if (AiConsent.askOnStart(AiConsent.get(context), hasKey)) {
            AiConsentSheet.ask(getChildFragmentManager(), getViewLifecycleOwner(), allowed -> {
                if (binding != null) showTip(day);
            });
            return;
        }
        if (!hasKey || !AiConsent.isAllowed(context)) {
            showLocalTip(day);
            return;
        }
        SharedPreferences prefs = prefs();
        String today = DateKeys.today();
        String saved = prefs.getString("daily_tip_content", "");
        if (today.equals(prefs.getString("daily_tip_date", "")) && !saved.isEmpty()) {
            binding.tvTipText.setText(saved);
            return;
        }
        // Today's data changes often (each glass of water): ask once while a tip is on its way,
        // and after a failure keep the app's own tip (which follows today's numbers) for the day.
        if (today.equals(tipFailedFor)) {
            showLocalTip(day);
            return;
        }
        if (today.equals(tipRequestedFor)) return;
        tipRequestedFor = today;
        binding.tvTipText.setText(R.string.home_tip_asking);
        // Based on yesterday and the week, not today: the tip is kept all day (TipStats).
        disposables.add(viewModel.getLastSevenDaysSync()
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(history -> askForTip(prefs, today, day, TipStats.recent(history, today, focus())),
                        e -> askForTip(prefs, today, day, TipStats.recent(null, today, focus()))));
    }

    /** Only your focus areas go to the AI (Settings › Focus areas). */
    private com.vitalflow.app.data.account.FocusChoice focus() {
        return com.vitalflow.app.data.account.FocusAreas.read(host.requireContext());
    }

    private void askForTip(SharedPreferences prefs, String today, DailyHealth day, String recentDays) {
        if (binding == null) return;
        viewModel.getGeminiRepository().getDailyTip(recentDays, new GeminiRepository.GeminiCallback() {
            @Override
            public void onSuccess(String tip) {
                tipRequestedFor = null;
                prefs.edit().putString("daily_tip_date", today).putString("daily_tip_content", tip).apply();
                if (binding != null) binding.tvTipText.setText(tip);
            }

            @Override
            public void onError(Throwable t) {
                // Not asked again today after a failure: the app's own tip stands in.
                tipRequestedFor = null;
                tipFailedFor = today;
                if (binding != null) showLocalTip(day);
            }
        });
    }

    private void showLocalTip(DailyHealth day) {
        disposables.add(viewModel.getLastSevenDaysSync()
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(history -> {
                    if (binding != null) binding.tvTipText.setText(InsightEngine.getInsight(day, history));
                }, e -> {
                    if (binding != null) binding.tvTipText.setText(InsightEngine.getInsight(day, null));
                }));
    }
}
