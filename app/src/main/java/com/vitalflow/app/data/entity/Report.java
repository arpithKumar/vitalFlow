package com.vitalflow.app.data.entity;

import java.util.List;

public class Report {
    public String userName;
    public String reportDate;

    // Cycle Data
    /** Every period log (the report works out the cycles from them). */
    public List<PeriodLog> recentCycles;
    /** Doses marked taken or skipped in the last 30 days. */
    public List<MedicationHistory> medicineHistory;

    // Health Stats
    public List<DailyHealth> last30DaysStats;
    public List<Vital> recentVitals;
    public List<Medication> activeMedications;
    /** The newest reading of each type, for the Report screen. */
    public List<Vital> latestVitals;

    /** Summary of the logs: written by the AI, or a message saying why there is none. */
    public String aiSummary;

    /** Training in the last 30 days; null when Fitness isn't shown for this person. */
    public com.vitalflow.app.data.fitness.FitnessFigures fitness;

    /** "AI-generated from your own logs, … Not medical advice."; null when the AI didn't write the summary. */
    public String aiNotice;

    public Report(String userName,
                  List<PeriodLog> recentCycles,
                  List<DailyHealth> stats,
                  List<Vital> vitals,
                  List<Medication> meds,
                  String aiSummary) {
        this.userName = userName;
        this.recentCycles = recentCycles;
        this.last30DaysStats = stats;
        this.recentVitals = vitals;
        this.activeMedications = meds;
        this.aiSummary = aiSummary;
        this.reportDate = new java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(new java.util.Date());
    }
}