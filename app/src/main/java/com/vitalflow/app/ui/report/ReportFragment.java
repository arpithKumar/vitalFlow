package com.vitalflow.app.ui.report;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.ViewCompat;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.vitalflow.app.R;
import com.vitalflow.app.ui.lumen.Motion;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.Report;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.databinding.FragmentReportBinding;
import com.vitalflow.app.databinding.ItemReportRowBinding;
import com.vitalflow.app.ui.lumen.StatusBarFit;
import com.vitalflow.app.ui.main.TabSwitcher;
import com.vitalflow.app.ui.vitals.VitalType;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.ExportDelivery;
import com.vitalflow.app.utils.DoseSchedule;
import com.vitalflow.app.utils.LoggedAverage;
import com.vitalflow.app.utils.MedSchedule;
import com.vitalflow.app.utils.NotificationHelper;
import com.vitalflow.app.utils.PdfReportManager;
import com.vitalflow.app.utils.UiUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;

import dagger.hilt.android.AndroidEntryPoint;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * The health report (Lumen v5): summary from the logs (AI, with its notice), 30-day averages,
 * today's adherence, the latest reading of each type, active medicines, and PDF / Excel export.
 * Every figure opens the screen it comes from.
 */
@AndroidEntryPoint
public class ReportFragment extends Fragment {

    @javax.inject.Inject
    com.vitalflow.app.data.people.CurrentPerson currentPerson;


    private static final String TAG = "ReportFragment";
    private static final int DEFAULT_WATER_GOAL_ML = 2000;
    private static final float DEFAULT_SLEEP_GOAL = 8f;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT);

    private FragmentReportBinding binding;
    private ReportViewModel viewModel;
    private final CompositeDisposable disposables = new CompositeDisposable();

    @Nullable
    /**
     * The export bar sits at the bottom of the screen above the gesture bar; the report scrolls
     * under it with room at the end so its last row isn't hidden.
     */
    private void pinExportBar() {
        View bar = binding.reportActions;
        int base = bar.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(bar, (v, insets) -> {
            int nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), base + nav);
            return insets;
        });
        View content = binding.reportContent;
        int contentBase = content.getPaddingBottom();
        bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int room = contentBase + v.getHeight();
            if (content.getPaddingBottom() != room) {
                content.setPadding(content.getPaddingLeft(), content.getPaddingTop(), content.getPaddingRight(), room);
            }
        });
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // A tab when Cycle isn't a focus area (fades like the others); otherwise a page over Home.
        if (com.vitalflow.app.ui.main.MainNavigation.reportIsTab()) Motion.tab(this);
        else Motion.drillDown(this);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentReportBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(ReportViewModel.class);
        StatusBarFit.apply(binding.getRoot(), binding.reportContent, binding.statusScrim, binding.scrollReport, null);
        pinExportBar();
        binding.btnBack.setOnClickListener(v -> requireActivity().getOnBackPressedDispatcher().onBackPressed());

        binding.avgWater.setOnClickListener(v -> openTab(R.id.homeFragment));
        binding.avgSleep.setOnClickListener(v -> openTab(R.id.homeFragment));
        binding.avgCycle.setOnClickListener(v -> openTab(R.id.periodFragment));
        showFocusAreas();
        binding.rowAdherence.setOnClickListener(v -> openTab(R.id.medsFragment));

        viewModel.getIsLoading().observe(getViewLifecycleOwner(), loading -> {
            boolean busy = Boolean.TRUE.equals(loading);
            binding.layoutReportLoading.setVisibility(busy ? View.VISIBLE : View.GONE);
            binding.layoutReportContent.setVisibility(busy ? View.GONE : View.VISIBLE);
            binding.reportActions.setVisibility(busy ? View.GONE : View.VISIBLE);
        });
        viewModel.getReportData().observe(getViewLifecycleOwner(), this::showReport);
        viewModel.getRegularity().observe(getViewLifecycleOwner(), this::showRegularity);
        viewModel.getErrorState().observe(getViewLifecycleOwner(), error -> {
            if (error != null && !error.isEmpty() && viewModel.claimError(error)) message(error, R.drawable.ic_tb_alert_circle);
        });
        viewModel.ensureReport();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
        binding = null;
    }

    private void openTab(@IdRes int tab) {
        TabSwitcher.open(this, tab);
    }

    private void showReport(@Nullable Report report) {
        if (report == null || binding == null) return;
        binding.tvReportDate.setText(getString(R.string.report_generated, report.reportDate));
        binding.tvAiSummary.setText(report.aiSummary);
        binding.tvAiNotice.setText(report.aiNotice);
        binding.tvAiNotice.setVisibility(report.aiNotice != null ? View.VISIBLE : View.GONE);
        binding.btnShareSummary.setOnClickListener(v -> share(report));

        showAverages(report.last30DaysStats);
        showAdherence(report.activeMedications);
        showVitals(report.latestVitals);
        showMedicines(report.activeMedications);
        showWorkouts(report.fitness);

        binding.btnExportPdf.setOnClickListener(v -> exportPdf(report));
        // The export shows its own progress and result.
        binding.btnExportExcel.setOnClickListener(v -> viewModel.getDataTransfer().export(requireContext()));
    }

    /** Sends the summary, with its notice, through any app. */
    private void share(Report report) {
        CharSequence summary = binding.tvAiSummary.getText();
        if (summary == null || summary.length() == 0) return;
        String text = getString(R.string.report_share_heading, report.reportDate) + "\n\n" + summary
                + (report.aiNotice != null ? "\n\n" + report.aiNotice : "");
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.report_share_subject))
                .putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(send, getString(R.string.report_share_via)));
    }

    /** Makes the PDF off the main thread and says where it went (or that it failed). */
    private void exportPdf(Report report) {
        Context app = requireContext().getApplicationContext();
        binding.btnExportPdf.setEnabled(false);
        disposables.add(Maybe.fromCallable(() -> PdfReportManager.createReport(app, report))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .doFinally(() -> {
                    if (binding != null) binding.btnExportPdf.setEnabled(true);
                })
                .subscribe(uri -> {
                            // Saved to Downloads (tapping the notification opens it), or shared on Android 8 and 9.
                            if (ExportDelivery.deliver(requireContext(), uri, ExportDelivery.Kind.PDF)) {
                                message(getString(R.string.report_pdf_saved), R.drawable.ic_tb_download);
                            }
                        },
                        e -> {
                            AppLog.error(TAG, "PDF not made", e);
                            message(getString(R.string.report_failed), R.drawable.ic_tb_alert_circle);
                        },
                        () -> message(getString(R.string.report_failed), R.drawable.ic_tb_alert_circle)));
    }

    private void message(String text, int icon) {
        if (binding == null) return;
        Context c = requireContext();
        UiUtils.showCustomSnackbar(binding.getRoot(), c, text, ContextCompat.getColor(c, R.color.lumen_ink),
                ContextCompat.getColor(c, R.color.lumen_signal), icon, null, null);
    }

    // --- 30-day averages: rings measure against the person's goals ---

    private void showAverages(@Nullable List<DailyHealth> days) {
        List<DailyHealth> list = days != null ? days : new ArrayList<>();
        OptionalDouble water = LoggedAverage.of(list.stream().mapToDouble(DailyHealth::getWaterIntakeMl).toArray());
        OptionalDouble sleep = LoggedAverage.of(list.stream().mapToDouble(d -> parseSleep(d.getSleepDuration())).toArray());
        var prefs = requireContext().getSharedPreferences("vital_prefs", Context.MODE_PRIVATE);
        int waterGoal = Math.max(1, prefs.getInt("daily_water_goal_ml", DEFAULT_WATER_GOAL_ML));
        float sleepGoal = Math.max(1f, prefs.getFloat("sleep_goal_hours", DEFAULT_SLEEP_GOAL));

        if (water.isPresent()) {
            binding.tvAvgWater.setText(getString(R.string.report_water_value,
                    String.format(Locale.getDefault(), "%.1f", water.getAsDouble() / 1000)));
            binding.ringWater.setProgress((float) Math.min(1, water.getAsDouble() / waterGoal));
        } else {
            binding.tvAvgWater.setText(R.string.report_none);
            binding.ringWater.setProgress(0);
        }
        if (sleep.isPresent()) {
            binding.tvAvgSleep.setText(getString(R.string.report_sleep_value,
                    String.format(Locale.getDefault(), "%.1f", sleep.getAsDouble())));
            binding.ringSleep.setProgress((float) Math.min(1, sleep.getAsDouble() / sleepGoal));
        } else {
            binding.tvAvgSleep.setText(R.string.report_none);
            binding.ringSleep.setProgress(0);
        }
    }

    /** Training in the last 30 days; hidden when Fitness isn't shown for this person. Opens the Fitness tab. */
    private void showWorkouts(@Nullable com.vitalflow.app.data.fitness.FitnessFigures f) {
        int shown = f != null ? View.VISIBLE : View.GONE;
        binding.headWorkouts.setVisibility(shown);
        binding.rowWorkouts.setVisibility(shown);
        if (f == null) return;
        binding.rowWorkouts.setOnClickListener(v -> TabSwitcher.open(this, R.id.fitnessFragment));
        if (f.empty()) {
            binding.tvWorkoutsCount.setText(R.string.report_workouts_none);
            binding.tvWorkoutsLine.setVisibility(View.GONE);
            return;
        }
        String time = com.vitalflow.app.ui.fitness.FitnessFormat.duration(requireContext(), f.minutes());
        binding.tvWorkoutsCount.setText(getResources().getQuantityString(R.plurals.report_workouts_count,
                f.workouts(), f.workouts(), time));
        StringBuilder line = new StringBuilder(getResources().getQuantityString(R.plurals.fitness_sets, f.sets(), f.sets()));
        if (f.weeksAtGoal() > 1) line.append(" · ").append(getResources().getQuantityString(R.plurals.report_workouts_streak, f.weeksAtGoal(), f.weeksAtGoal()));
        if (!f.bests().isEmpty()) line.append(" · ").append(getString(R.string.report_workouts_bests, String.join(", ", f.bests())));
        binding.tvWorkoutsLine.setText(line);
        binding.tvWorkoutsLine.setVisibility(View.VISIBLE);
    }

    /** Areas turned off in Settings › Focus areas leave the report (their logs are kept). */
    private void showFocusAreas() {
        // Your focus areas shape your own report; someone else's follows what's tracked for them.
        com.vitalflow.app.data.account.FocusChoice focus = currentPerson.isYou()
                ? com.vitalflow.app.data.account.FocusAreas.read(requireContext())
                : com.vitalflow.app.data.account.FocusChoice.ALL;
        boolean meds = focus.has(com.vitalflow.app.data.account.FocusChoice.MEDICINES);
        binding.avgCycle.setVisibility(focus.has(com.vitalflow.app.data.account.FocusChoice.CYCLE) ? View.VISIBLE : View.GONE);
        binding.avgSleep.setVisibility(focus.has(com.vitalflow.app.data.account.FocusChoice.SLEEP) ? View.VISIBLE : View.GONE);
        for (View v : new View[]{binding.headAdherence, binding.rowAdherence, binding.headMeds, binding.containerMeds}) {
            v.setVisibility(meds ? View.VISIBLE : View.GONE);
        }
        // As a tab (Cycle off) there is nothing to go back to.
        binding.btnBack.setVisibility(com.vitalflow.app.ui.main.MainNavigation.reportIsTab() ? View.GONE : View.VISIBLE);
    }

    private void showRegularity(@Nullable CycleRegularity.Level level) {
        if (binding == null) return;
        CycleRegularity.Level l = level != null ? level : CycleRegularity.Level.UNKNOWN;
        switch (l) {
            case REGULAR -> binding.tvCycleRegularity.setText(R.string.report_cycle_regular);
            case MILD -> binding.tvCycleRegularity.setText(R.string.report_cycle_mild);
            case IRREGULAR -> binding.tvCycleRegularity.setText(R.string.report_cycle_irregular);
            default -> binding.tvCycleRegularity.setText(R.string.report_none);
        }
        binding.ringCycle.setProgress(l == CycleRegularity.Level.UNKNOWN ? 0 : 1);
    }

    // --- Today's adherence ---

    private void showAdherence(@Nullable List<Medication> meds) {
        TodayAdherence a = TodayAdherence.of(meds, LocalDate.now());
        binding.ringAdherence.setProgress(a.percent() / 100f);
        // Nothing due: a dash, not "0%", which would read as missed doses.
        if (a.level() == TodayAdherence.Level.NONE) binding.tvMedAdherencePercent.setText(R.string.report_none);
        else binding.tvMedAdherencePercent.setText(getString(R.string.report_adherence_percent, a.percent()));
        binding.tvAdherenceLevel.setText(switch (a.level()) {
            case GREAT -> R.string.report_adherence_great;
            case GOOD -> R.string.report_adherence_good;
            case LOW -> R.string.report_adherence_low;
            default -> R.string.report_adherence_none;
        });
        boolean any = a.level() != TodayAdherence.Level.NONE;
        binding.tvMedAdherenceLabel.setVisibility(any ? View.VISIBLE : View.GONE);
        if (any) {
            binding.tvMedAdherenceLabel.setText(getResources().getQuantityString(R.plurals.report_doses_taken,
                    a.expected(), a.taken(), a.expected()));
        }
    }

    // --- Rows: latest readings and active medicines ---

    private void showVitals(@Nullable List<Vital> latest) {
        binding.containerVitals.removeAllViews();
        if (latest == null || latest.isEmpty()) {
            note(binding.containerVitals, R.string.report_no_vitals);
            return;
        }
        for (Vital v : latest) {
            VitalType type = VitalType.of(v.getType());
            if (type == null) continue;
            String value = v.getValue1();
            if (v.getValue2() != null && !v.getValue2().isEmpty()) value += "/" + v.getValue2();
            row(binding.containerVitals, type.icon, type.hue, type.wash, getString(type.label), null, value, type.unit,
                    R.id.vitalsFragment);
        }
    }

    private void showMedicines(@Nullable List<Medication> meds) {
        binding.containerMeds.removeAllViews();
        LocalDate today = LocalDate.now();
        int shown = 0;
        if (meds != null) {
            for (Medication m : meds) {
                if (MedSchedule.isEnded(m, today) || MedSchedule.isUpcoming(m, today)) continue;
                List<String> times = new ArrayList<>();
                for (int minutes : DoseSchedule.forMedication(m.getDoseTimes(), m.getTime(), m.getFrequencyPerDay())) {
                    times.add(DoseSchedule.time(minutes).format(CLOCK));
                }
                String dose = m.getDosage() != null ? m.getDosage().trim() : "";
                String when = String.join(", ", times);
                String detail = dose.isEmpty() ? when : when.isEmpty() ? dose : getString(R.string.report_med_detail, dose, when);
                row(binding.containerMeds, R.drawable.ic_tb_pill, R.color.lumen_hue_violet, R.color.lumen_wash_violet,
                        m.getName(), detail, null, null, R.id.medsFragment);
                shown++;
            }
        }
        if (shown == 0) note(binding.containerMeds, R.string.report_no_meds);
    }

    private void row(LinearLayout container, int icon, int hue, int wash, String label, @Nullable String sub,
                     @Nullable String value, @Nullable String unit, @IdRes int opens) {
        ItemReportRowBinding r = ItemReportRowBinding.inflate(LayoutInflater.from(requireContext()), container, false);
        Context c = requireContext();
        r.imgRowIcon.setImageResource(icon);
        r.imgRowIcon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(c, hue)));
        r.imgRowIcon.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(c, wash)));
        r.tvRowLabel.setText(label);
        r.tvRowSub.setText(sub);
        r.tvRowSub.setVisibility(sub != null && !sub.isEmpty() ? View.VISIBLE : View.GONE);
        r.tvRowValue.setText(value);
        r.tvRowValue.setVisibility(value != null ? View.VISIBLE : View.GONE);
        r.tvRowUnit.setText(unit);
        r.tvRowUnit.setVisibility(unit != null && !unit.isEmpty() ? View.VISIBLE : View.GONE);
        r.getRoot().setOnClickListener(v -> openTab(opens));
        container.addView(r.getRoot());
    }

    private void note(LinearLayout container, int text) {
        TextView tv = new TextView(requireContext());
        tv.setText(text);
        tv.setTextSize(14);
        tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.lumen_muted));
        container.addView(tv);
    }

    /** "7h 30m" → 7.5; anything else → 0 (not logged). */
    private static double parseSleep(@Nullable String sleep) {
        if (sleep == null) return 0;
        try {
            String[] parts = sleep.split("h");
            double hours = Double.parseDouble(parts[0].trim());
            double minutes = parts.length > 1 ? Double.parseDouble(parts[1].replace("m", "").trim()) : 0;
            return hours + minutes / 60.0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
