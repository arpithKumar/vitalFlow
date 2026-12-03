package com.vitalflow.app.ui.home;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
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
import com.vitalflow.app.ui.report.ReportViewModel;
import com.vitalflow.app.ui.story.WrappedDialogFragment;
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

        binding.imgProfile.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_home_to_profile));
        binding.cardMeds.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_homeFragment_to_medsFragment));
        binding.cardVitals.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_homeFragment_to_vitalsFragment));

        if (Calendar.getInstance().get(Calendar.DAY_OF_MONTH) <= 3) {
            binding.cardWrappedTrigger.setVisibility(View.VISIBLE);
            binding.cardWrappedTrigger.setOnClickListener(v ->
                    new WrappedDialogFragment().show(getParentFragmentManager(), "Wrapped"));
        }
    }

    private void loadUser() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || binding == null) return;
        String name = user.getDisplayName();
        if (name != null && !name.isEmpty()) binding.tvUserName.setText(name.split(" ")[0]);
        if (user.getPhotoUrl() != null) {
            Glide.with(host).load(user.getPhotoUrl())
                    .placeholder(R.drawable.ic_user_dummy).error(R.drawable.ic_user_dummy)
                    .into(binding.imgProfile);
        }
    }

    private void showGreeting() {
        switch (Greeting.forHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))) {
            case MORNING:
                greet("Good Morning,", R.color.bg_streak_card, R.raw.anim_greeting_day);
                break;
            case AFTERNOON:
                greet("Good Afternoon,", R.color.bg_insight_positive, R.raw.anim_greeting_day);
                break;
            default:
                greet("Good Evening,", R.color.bg_date_start, R.raw.anim_greeting_night);
                break;
        }
    }

    private void greet(String text, int heroColor, int animation) {
        binding.tvGreeting.setText(text);
        binding.cardHealthPet.setCardBackgroundColor(ContextCompat.getColor(requireContext(), heroColor));
        binding.lottieGreeting.setAnimation(animation);
        binding.lottieGreeting.playAnimation();
    }

    // --- Streak ---

    private SharedPreferences prefs() {
        return requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
    }

    private void showStreak() {
        if (binding == null) return;
        int shown = Streak.shown(prefs().getString("last_streak_date", ""), prefs().getInt("streak_count", 0), LocalDate.now());
        binding.tvStreakCount.setText("🔥 " + shown + " Days");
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
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(binding.imgProfile, "scaleX", 1.0f, 1.06f, 1.0f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(binding.imgProfile, "scaleY", 1.0f, 1.06f, 1.0f);
        for (ObjectAnimator a : new ObjectAnimator[]{scaleX, scaleY}) {
            a.setDuration(2000);
            a.setRepeatCount(ObjectAnimator.INFINITE);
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
                    Toast.makeText(getContext(), "Gathering data for PDF...", Toast.LENGTH_SHORT).show();
                    NotificationHelper.showDownloadProgress(requireContext());
                    reports.generateFullReport();
                }

                @Override
                public void onExportExcelClicked() {
                    if (prefs().getBoolean("is_pro_member", false)) {
                        Toast.makeText(getContext(), "Generating Excel Backup...", Toast.LENGTH_SHORT).show();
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
                            .setTitle("Restore Data")
                            .setMessage("Select a previously exported VitalFlow Excel (.xlsx) file to restore your medications.")
                            .setPositiveButton("Select File", (dialog, which) -> host.pickRestoreFile())
                            .setNegativeButton("Cancel", null)
                            .show();
                }
            });
            sheet.show(getChildFragmentManager(), "HomeMenuSheet");
        });

        // Both are delivered again to every new view (back from another screen, rotation).
        reports.getReportData().observe(getViewLifecycleOwner(), report -> {
            if (!reports.claimForExport(report)) return;
            Uri pdf = PdfReportManager.createReport(requireContext(), report);
            if (pdf != null) NotificationHelper.showDownloadComplete(requireContext(), pdf);
            else Toast.makeText(getContext(), "Failed to save report.", Toast.LENGTH_SHORT).show();
        });
        reports.getErrorState().observe(getViewLifecycleOwner(), error -> {
            if (reports.claimError(error)) Toast.makeText(getContext(), error, Toast.LENGTH_LONG).show();
        });
    }

    private void showUpgradeDialog() {
        String[] features = {
                "📊  Export Data to Excel (Doctor Ready)",
                "☁️  Secure Cloud Backup & Sync",
                "🤖  Advanced AI Health Insights",
                "📈  Unlimited History Trends",
                "🚫  Ad-Free Experience"
        };
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Unlock VitalFlow Premium 👑")
                .setItems(features, null)
                .setPositiveButton("Subscribe - $4.99/mo", (dialog, which) -> {
                    // Mock purchase (no billing yet).
                    prefs().edit().putBoolean("is_pro_member", true).apply();
                    host.celebrate();
                    Toast.makeText(getContext(), "Welcome to Pro! You can now export to Excel.", Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Maybe Later", (dialog, which) -> dialog.dismiss())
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
                    host.startActivity(Intent.createChooser(send, "Share Medical Summary with..."));
                }, e -> {
                    host.dismissLoading();
                    if (getContext() != null) Toast.makeText(getContext(), "Error gathering your data", Toast.LENGTH_SHORT).show();
                }));
    }

    // --- Daily tip ---

    /**
     * Today's tip: the AI tip when AI is on (fetched once a day and kept), otherwise the app's own
     * tip from the last week. One source per day, so the text no longer flips between the two.
     */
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
        binding.tvTipText.setText("Asking AI Coach...");
        String stats = String.format(Locale.US, "Water: %dml/%dml, Steps: %d, Sleep: %s, Mood: %d/5",
                day.getWaterIntakeMl(), day.getWaterGoalMl(), day.getStepCount(), day.getSleepDuration(), day.getMoodRating());
        viewModel.getGeminiRepository().getDailyTip(stats, new GeminiRepository.GeminiCallback() {
            @Override
            public void onSuccess(String tip) {
                prefs.edit().putString("daily_tip_date", today).putString("daily_tip_content", tip).apply();
                if (binding != null) binding.tvTipText.setText(tip);
            }

            @Override
            public void onError(Throwable t) {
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
