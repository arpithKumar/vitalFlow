package com.vitalflow.app.ui.report;

import android.content.Context;
import com.vitalflow.app.R;
import com.vitalflow.app.utils.AppLog;
import dagger.hilt.android.qualifiers.ApplicationContext;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.firebase.auth.FirebaseAuth;
import com.vitalflow.app.ai.safety.AiException;
import com.vitalflow.app.ai.safety.AiNotice;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Report;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.data.repository.CycleRepository;
import com.vitalflow.app.data.repository.DailyHealthRepository;
import com.vitalflow.app.data.repository.DataTransfer;
import com.vitalflow.app.data.repository.GeminiRepository;
import com.vitalflow.app.data.repository.MedicationRepository;
import com.vitalflow.app.data.repository.VitalsRepository;
import com.vitalflow.app.privacy.AiNotAllowedException;
import com.vitalflow.app.utils.LoggedAverage;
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

    private final DailyHealthRepository days;
    private final CycleRepository cycle;
    private final MedicationRepository medications;
    private final VitalsRepository vitals;
    private final DataTransfer dataTransfer;
    private final GeminiRepository geminiRepository;
    private final CompositeDisposable disposables = new CompositeDisposable();

    private final MutableLiveData<Report> reportState = new MutableLiveData<>();
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorState = new MutableLiveData<>();
    private final Context app;
    /** How regular the cycle is, from all period logs (the report itself lists the latest three). */
    private final MutableLiveData<CycleRegularity.Level> regularity = new MutableLiveData<>(CycleRegularity.Level.UNKNOWN);
    private final com.vitalflow.app.data.people.PeopleRepository people;
    private final com.vitalflow.app.data.fitness.FitnessRepository fitness;
    private final OnlyOnce<Report> exported = new OnlyOnce<>();
    private final OnlyOnce<String> reportedErrors = new OnlyOnce<>();

    @Inject
    public ReportViewModel(@ApplicationContext Context app, DailyHealthRepository days, CycleRepository cycle,
                           MedicationRepository medications, VitalsRepository vitals, DataTransfer dataTransfer,
                           GeminiRepository geminiRepository,
                           com.vitalflow.app.data.people.PeopleRepository people,
                           com.vitalflow.app.data.fitness.FitnessRepository fitness) {
        this.people = people;
        this.fitness = fitness;
        this.app = app;
        this.days = days;
        this.cycle = cycle;
        this.medications = medications;
        this.vitals = vitals;
        this.dataTransfer = dataTransfer;
        this.geminiRepository = geminiRepository;
    }

    /** "Export Excel": every record to an Excel file in Downloads. */
    public DataTransfer getDataTransfer() {
        return dataTransfer;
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

    public LiveData<CycleRegularity.Level> getRegularity() {
        return regularity;
    }

    /** @return true if this report still has to be saved as a file; later deliveries return false */
    public boolean claimForExport(Report report) {
        return exported.claim(report);
    }

    /** @return true if this error has not been shown yet */
    public boolean claimError(String message) {
        return reportedErrors.claim(message);
    }

    /**
     * The Report screen's report, made once: turning the phone or coming back from a share doesn't
     * make it again (or ask the AI again).
     */
    public void ensureReport() {
        if (reportState.getValue() != null || Boolean.TRUE.equals(isLoading.getValue())) return;
        generateFullReport();
    }

    /** A new report every time (Home's PDF button). */
    public void generateFullReport() {
        isLoading.setValue(true);
        // Someone you look after: the report is theirs, under their name, with no AI summary
        // (the assistant is yours only).
        com.vitalflow.app.data.people.Person shown = people.shownNow();
        String userName = shown != null ? shown.name
                : FirebaseAuth.getInstance().getCurrentUser() != null
                ? FirebaseAuth.getInstance().getCurrentUser().getDisplayName()
                : null; // the PDF falls back to the onboarding name

        // 3. RX ZIP: Fetch 4 sources in Parallel
        Single<List<DailyHealth>> healthSource = days.lastThirtyDays().subscribeOn(Schedulers.io());
        // Every period log: the report works out real cycles from them (not the last few logged days).
        Single<List<PeriodLog>> cycleSource = cycle.allOnce().subscribeOn(Schedulers.io());
        long monthAgo = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000;
        Single<List<MedicationHistory>> historySource = medications.historySince(monthAgo).subscribeOn(Schedulers.io());
        Single<List<Medication>> medSource = medications.allOnce().subscribeOn(Schedulers.io());

        // Every reading, newest first (the report and the AI get the latest ten).
        Single<List<Vital>> vitalSource = vitals.allOnce()
                .subscribeOn(Schedulers.io())
                .map(list -> list.stream()
                        .sorted((v1, v2) -> Long.compare(v2.getTimestamp(), v1.getTimestamp()))
                        .collect(Collectors.toList()));
        // Training: the shown person's, when Fitness is shown for them (your focus areas, or what's tracked for them).
        String whose = shown != null ? shown.id : com.vitalflow.app.data.people.Person.YOU;
        boolean withFitness = shown != null ? shown.tracks("Fitness")
                : com.vitalflow.app.data.account.FocusAreas.read(app).has(com.vitalflow.app.data.account.FocusChoice.FITNESS);
        Single<List<com.vitalflow.app.data.fitness.Workout>> workoutSource = withFitness
                ? fitness.workoutsOf(whose) : Single.just(new java.util.ArrayList<>());
        Single<List<com.vitalflow.app.data.fitness.WorkoutSet>> setSource = withFitness
                ? fitness.setsOf(whose) : Single.just(new java.util.ArrayList<>());
        disposables.add(cycle.allOnce().subscribeOn(Schedulers.io())
                .map(CycleRegularity::level)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(regularity::setValue, e -> AppLog.warn("ReportViewModel", "Cycle regularity not worked out", e)));

        disposables.add(
                Single.zip(healthSource, cycleSource, medSource, vitalSource, historySource, workoutSource, setSource,
                                (health, cycles, meds, all, history, workouts, sets) -> {
                                    RawData raw = new RawData(health, cycles, meds,
                                            all.subList(0, Math.min(10, all.size())), LatestVitals.of(all), history);
                                    if (withFitness) {
                                        raw.workouts = workouts;
                                        raw.sets = sets;
                                        raw.fitness = com.vitalflow.app.data.fitness.FitnessFigures.of(workouts, sets,
                                                com.vitalflow.app.data.fitness.FitnessSettings.of(app).weekGoal(),
                                                LocalDate.now(), java.time.ZoneId.systemDefault());
                                    }
                                    return raw;
                                })
                        .flatMap(data -> {
                            if (shown != null) {
                                Report report = new Report(userName, data.cycles, data.health, data.vitals, data.meds,
                                        app.getString(R.string.report_summary_family, shown.firstName()));
                                report.latestVitals = data.latest;
                                report.medicineHistory = data.history;
                                report.fitness = data.fitness;
                                return Single.just(report);
                            }
                            // The AI gets the logged numbers only: no name or account details.
                            LocalDate today = LocalDate.now();
                            LocalDate start = AiNotice.last30DaysStart(today);
                            String loggedData = buildLoggedData(data.health, data.cycles, data.vitals, data.meds)
                                    + (data.fitness != null ? "Training:\n" + com.vitalflow.app.data.fitness.FitnessForAi.text(
                                    data.workouts, data.sets, data.fitness.weekGoal(), today, java.time.ZoneId.systemDefault()) : "");
                            String period = start + " to " + today;

                            return Single.<Report>create(emitter ->
                                    geminiRepository.summarizeReport(loggedData, period, new GeminiRepository.GeminiCallback() {
                                        @Override
                                        public void onSuccess(String aiSummary) {
                                            Report report = new Report(userName, data.cycles, data.health, data.vitals, data.meds, aiSummary);
                                            report.aiNotice = AiNotice.report(start, today, Locale.getDefault());
                                            report.latestVitals = data.latest;
                                            report.medicineHistory = data.history;
                                report.fitness = data.fitness;
                                            emitter.onSuccess(report);
                                        }

                                        @Override
                                        public void onError(Throwable t) {
                                            // The report still works without the AI summary.
                                            String summary = t instanceof AiNotAllowedException
                                                    ? app.getString(R.string.report_summary_off)
                                                    : app.getString(R.string.report_summary_failed, AiException.messageFor(t));
                                            Report report = new Report(userName, data.cycles, data.health, data.vitals, data.meds, summary);
                                            report.latestVitals = data.latest;
                                            report.medicineHistory = data.history;
                                report.fitness = data.fitness;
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
                                    AppLog.error("ReportViewModel", "Report not made", throwable);
                                    errorState.setValue(app.getString(R.string.report_failed));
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
        List<Vital> latest;
        List<MedicationHistory> history;
        @androidx.annotation.Nullable com.vitalflow.app.data.fitness.FitnessFigures fitness;
        List<com.vitalflow.app.data.fitness.Workout> workouts = new java.util.ArrayList<>();
        List<com.vitalflow.app.data.fitness.WorkoutSet> sets = new java.util.ArrayList<>();

        RawData(List<DailyHealth> h, List<PeriodLog> c, List<Medication> m, List<Vital> v, List<Vital> latest,
                List<MedicationHistory> history) {
            this.history = history;
            this.health = h;
            this.cycles = c;
            this.meds = m;
            this.vitals = v;
            this.latest = latest;
        }
    }

    /** The person's logged data as plain lines, for the AI summary. */
    private String buildLoggedData(List<DailyHealth> stats, List<PeriodLog> cycles, List<Vital> vitals, List<Medication> meds) {
        // Only your focus areas go to the AI (Settings › Focus areas); water always.
        com.vitalflow.app.data.account.FocusChoice focus = com.vitalflow.app.data.account.FocusAreas.read(app);
        boolean withSleep = focus.has(com.vitalflow.app.data.account.FocusChoice.SLEEP);
        boolean withCycle = focus.has(com.vitalflow.app.data.account.FocusChoice.CYCLE);
        boolean withMeds = focus.has(com.vitalflow.app.data.account.FocusChoice.MEDICINES);
        List<Vital> readings = new java.util.ArrayList<>();
        if (vitals != null) {
            for (Vital v : vitals) {
                boolean weight = "Weight".equals(v.getType());
                if (focus.has(weight ? com.vitalflow.app.data.account.FocusChoice.WEIGHT
                        : com.vitalflow.app.data.account.FocusChoice.HEART)) readings.add(v);
            }
        }
        StringBuilder sb = new StringBuilder();
        // Averages count only days with a value, so days without a log don't read as zero.
        int days = stats == null ? 0 : stats.size();
        java.util.OptionalDouble sleep = LoggedAverage.of(stats == null ? new double[0]
                : stats.stream().mapToDouble(d -> parseSleep(d.getSleepDuration())).toArray());
        java.util.OptionalDouble water = LoggedAverage.of(stats == null ? new double[0]
                : stats.stream().mapToDouble(DailyHealth::getWaterIntakeMl).toArray());
        long sleepDays = stats == null ? 0 : stats.stream().filter(d -> parseSleep(d.getSleepDuration()) > 0).count();
        long waterDays = stats == null ? 0 : stats.stream().filter(d -> d.getWaterIntakeMl() > 0).count();
        sb.append("Days with any log: ").append(days).append('\n');
        if (withSleep) {
            sb.append("Sleep: ").append(!sleep.isPresent() ? "not logged"
                    : String.format(Locale.ROOT, "%.1f hours on average over %d days", sleep.getAsDouble(), sleepDays)).append('\n');
        }
        sb.append("Water: ").append(!water.isPresent() ? "not logged"
                : Math.round(water.getAsDouble()) + " ml on average over " + waterDays + " days").append('\n');

        List<com.vitalflow.app.ui.period.CyclePrediction.Cycle> found = ReportFigures.cycles(cycles);
        // Cycle isn't a focus area: nothing about periods is sent.
        if (withCycle && found.isEmpty()) {
            sb.append("Periods (latest first): none logged\n");
        } else if (withCycle) {
            sb.append("Periods (latest first):\n");
            for (com.vitalflow.app.ui.period.CyclePrediction.Cycle c : found) {
                sb.append("- started ").append(c.start()).append(", ").append(c.durationDays()).append(" days of flow");
                if (c.lengthDays() > 0) sb.append(", ").append(c.lengthDays()).append(" days after the previous start");
                sb.append('\n');
            }
        }

        sb.append("Recent readings: ");
        if (readings.isEmpty()) {
            sb.append("none\n");
        } else {
            sb.append('\n');
            for (Vital v : readings) {
                sb.append("- ").append(v.getType()).append(' ').append(v.getValue1());
                if (v.getValue2() != null) sb.append('/').append(v.getValue2());
                sb.append(' ').append(v.getUnit() == null ? "" : v.getUnit()).append('\n');
            }
        }

        if (!withMeds) return sb.toString();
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
        } catch (NumberFormatException | NullPointerException e) { // not "7h 30m"
            return 0;
        }
    }

    @Override
    protected void onCleared() {
        disposables.clear();
    }
}