package com.vitalflow.app.ui.report;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.firebase.auth.FirebaseAuth;
import com.vitalflow.app.ai.safety.AiException;
import com.vitalflow.app.ai.safety.AiNotice;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Report;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.privacy.AiNotAllowedException;
import com.vitalflow.app.utils.OnlyOnce;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

@HiltViewModel
public class ReportViewModel extends ViewModel {

    private final AppDao appDao;
    private final GeminiRepository geminiRepository;
    private final CompositeDisposable disposables = new CompositeDisposable();

    private final MutableLiveData<Report> reportState = new MutableLiveData<>();
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorState = new MutableLiveData<>();
    private final OnlyOnce<Report> exported = new OnlyOnce<>();
    private final OnlyOnce<String> reportedErrors = new OnlyOnce<>();

    @Inject
    public ReportViewModel(AppDao appDao, GeminiRepository geminiRepository) {
        this.appDao = appDao;
        this.geminiRepository = geminiRepository;
    }

    public AppDao getAppDao() {
        return appDao;
    }

    public LiveData<Report> getReportData() {
        return reportState;
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public LiveData<String> getErrorState() {
        return errorState;
    }

    /** @return true if this report still has to be saved as a file; later deliveries return false */
    public boolean claimForExport(Report report) {
        return exported.claim(report);
    }

    /** @return true if this error has not been shown yet */
    public boolean claimError(String message) {
        return reportedErrors.claim(message);
    }

    public void generateFullReport() {
        isLoading.setValue(true);
        String userName = FirebaseAuth.getInstance().getCurrentUser() != null
                ? FirebaseAuth.getInstance().getCurrentUser().getDisplayName()
                : "VitalFlow User";

        // 3. RX ZIP: Fetch 4 sources in Parallel
        Single<List<DailyHealth>> healthSource = appDao.getLast30DaysSync().subscribeOn(Schedulers.io());
        Single<List<PeriodLog>> cycleSource = appDao.getLast3CyclesSync().subscribeOn(Schedulers.io());
        Single<List<Medication>> medSource = appDao.getAllMedicationsSync().subscribeOn(Schedulers.io());

        // Fetch Vitals & Sort/Limit in background
        Single<List<Vital>> vitalSource = appDao.getAllVitalsSync()
                .subscribeOn(Schedulers.io())
                .map(list -> list.stream()
                        .sorted((v1, v2) -> Long.compare(v2.getTimestamp(), v1.getTimestamp()))
                        .limit(10)
                        .collect(Collectors.toList()));

        disposables.add(
                Single.zip(healthSource, cycleSource, medSource, vitalSource,
                                (health, cycles, meds, vitals) -> {
                                    // Create container object to pass to next step
                                    return new RawData(health, cycles, meds, vitals);
                                })
                        .flatMap(data -> {
                            // The AI gets the logged numbers only: no name or account details.
                            LocalDate today = LocalDate.now();
                            LocalDate start = AiNotice.last30DaysStart(today);
                            String loggedData = buildLoggedData(data.health, data.cycles, data.vitals, data.meds);
                            String period = start + " to " + today;

                            return Single.<Report>create(emitter ->
                                    geminiRepository.summarizeReport(loggedData, period, new GeminiRepository.GeminiCallback() {
                                        @Override
                                        public void onSuccess(String aiSummary) {
                                            Report report = new Report(userName, data.cycles, data.health, data.vitals, data.meds, aiSummary);
                                            report.aiNotice = AiNotice.report(start, today, Locale.getDefault());
                                            report.regularityScore = calculateRegularity(data.cycles);
                                            emitter.onSuccess(report);
                                        }

                                        @Override
                                        public void onError(Throwable t) {
                                            // The report still works without the AI summary.
                                            String summary = t instanceof AiNotAllowedException
                                                    ? "AI summary is off. Turn on AI features in Settings to include one."
                                                    : "No AI summary this time. " + AiException.messageFor(t);
                                            Report report = new Report(userName, data.cycles, data.health, data.vitals, data.meds, summary);
                                            report.regularityScore = calculateRegularity(data.cycles);
                                            emitter.onSuccess(report);
                                        }
                                    }));
                        })
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(
                                report -> {
                                    reportState.setValue(report);
                                    isLoading.setValue(false);
                                },
                                throwable -> {
                                    errorState.setValue("Failed to generate report: " + throwable.getMessage());
                                    isLoading.setValue(false);
                                }
                        )
        );
    }

    private static class RawData {
        List<DailyHealth> health;
        List<PeriodLog> cycles;
        List<Medication> meds;
        List<Vital> vitals;

        RawData(List<DailyHealth> h, List<PeriodLog> c, List<Medication> m, List<Vital> v) {
            this.health = h;
            this.cycles = c;
            this.meds = m;
            this.vitals = v;
        }
    }

    /** The person's logged data as plain lines, for the AI summary. */
    private String buildLoggedData(List<DailyHealth> stats, List<PeriodLog> cycles, List<Vital> vitals, List<Medication> meds) {
        StringBuilder sb = new StringBuilder();
        // Averages count only days with a value, so days without a log don't read as zero.
        int days = stats == null ? 0 : stats.size();
        double[] sleep = stats == null ? new double[0]
                : stats.stream().mapToDouble(d -> parseSleep(d.getSleepDuration())).filter(h -> h > 0).toArray();
        int[] water = stats == null ? new int[0]
                : stats.stream().mapToInt(DailyHealth::getWaterIntakeMl).filter(ml -> ml > 0).toArray();
        sb.append("Days with any log: ").append(days).append('\n');
        sb.append("Sleep: ").append(sleep.length == 0 ? "not logged"
                : String.format(Locale.ROOT, "%.1f hours on average over %d days", average(sleep), sleep.length)).append('\n');
        sb.append("Water: ").append(water.length == 0 ? "not logged"
                : Math.round(average(water)) + " ml on average over " + water.length + " days").append('\n');

        sb.append("Period logs: ");
        if (cycles == null || cycles.isEmpty()) {
            sb.append("none\n");
        } else {
            sb.append('\n');
            for (PeriodLog c : cycles) {
                sb.append("- ").append(c.date).append(": flow ").append(c.isFlow ? c.flowIntensity : "none").append('\n');
            }
        }

        sb.append("Recent readings: ");
        if (vitals == null || vitals.isEmpty()) {
            sb.append("none\n");
        } else {
            sb.append('\n');
            for (Vital v : vitals) {
                sb.append("- ").append(v.getType()).append(' ').append(v.getValue1());
                if (v.getValue2() != null) sb.append('/').append(v.getValue2());
                sb.append(' ').append(v.getUnit() == null ? "" : v.getUnit()).append('\n');
            }
        }

        sb.append("Medicines: ");
        if (meds == null || meds.isEmpty()) {
            sb.append("none\n");
        } else {
            sb.append('\n');
            for (Medication m : meds) {
                sb.append("- ").append(m.getName()).append(' ').append(m.getDosage() == null ? "" : m.getDosage())
                        .append(", taken today ").append(m.getTimesTakenToday()).append(" of ")
                        .append(m.getFrequencyPerDay()).append('\n');
            }
        }
        return sb.toString();
    }

    private static double average(double[] values) {
        double sum = 0;
        for (double v : values) sum += v;
        return sum / values.length;
    }

    private static double average(int[] values) {
        double sum = 0;
        for (int v : values) sum += v;
        return sum / values.length;
    }

    private double parseSleep(String sleepStr) {
        try {
            // "7h 30m" -> 7.5
            String[] parts = sleepStr.split("h");
            double hours = Double.parseDouble(parts[0].trim());
            double minutes = 0;
            if (parts.length > 1) {
                minutes = Double.parseDouble(parts[1].replace("m", "").trim());
            }
            return hours + (minutes / 60.0);
        } catch (Exception e) {
            return 0;
        }
    }

    private String calculateRegularity(List<PeriodLog> logs) {
        if (logs == null || logs.size() < 2) return "Insufficient Data";

        // Safe sort
        try {
            logs.sort(Comparator.comparing(o -> o.date));
        } catch (Exception e) {
            return "Data Error";
        }

        List<Integer> lengths = new java.util.ArrayList<>();
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT);

        for (int i = 0; i < logs.size() - 1; i++) {
            try {
                long diff = sdf.parse(logs.get(i + 1).date).getTime() - sdf.parse(logs.get(i).date).getTime();
                int days = (int) (diff / (1000 * 60 * 60 * 24));
                if (days > 15 && days < 45) lengths.add(days);
            } catch (Exception ignored) {
            }
        }

        if (lengths.isEmpty()) return "Insufficient Data";

        int variation = java.util.Collections.max(lengths) - java.util.Collections.min(lengths);
        int avg = (int) lengths.stream().mapToInt(Integer::intValue).average().orElse(28);

        if (variation <= 7) return "Regular (Avg " + avg + " days)";
        if (variation <= 10) return "Mildly Irregular";
        return "Irregular (Var " + variation + " days)";
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        disposables.clear();
    }
}