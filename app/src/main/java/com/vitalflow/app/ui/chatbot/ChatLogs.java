package com.vitalflow.app.ui.chatbot;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.ui.period.CyclePrediction;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The person's own logs, as plain lines sent with each typed chat message so the assistant can
 * answer questions about them: the last 7 days (water, steps, sleep, mood), today's doses and the
 * last 7 days' taken/skipped counts by medicine name, recent readings and the cycle day. Never a
 * name, email or account details (owner's decision, 16 Dec 2026; docs/AI_SAFETY.md §5).
 */
final class ChatLogs {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private static final int READINGS_PER_TYPE = 3;

    /** Everything the lines are made from. Holds no account details. */
    static final class Data {
        LocalDate today;
        LocalDateTime now;
        ZoneId zone = ZoneId.systemDefault();
        @Nullable List<DailyHealth> week;
        @Nullable List<DosesToday.Dose> doses;
        @Nullable List<MedicationHistory> history;
        @Nullable List<Vital> vitals;
        @Nullable List<PeriodLog> periods;
        /** Only your focus areas are sent (water and mood always). */
        com.vitalflow.app.data.account.FocusChoice focus = com.vitalflow.app.data.account.FocusChoice.ALL;
    }

    private ChatLogs() {
    }

    static String text(Data d) {
        StringBuilder out = new StringBuilder("Last 7 days:\n").append(WeekForAi.days(d.week, d.today, d.focus));
        if (d.focus.has(com.vitalflow.app.data.account.FocusChoice.MEDICINES)) {
            doses(out, d.doses);
            history(out, d);
        }
        if (d.focus.has(com.vitalflow.app.data.account.FocusChoice.HEART) || d.focus.has(com.vitalflow.app.data.account.FocusChoice.WEIGHT)) {
            readings(out, d);
        }
        if (d.focus.has(com.vitalflow.app.data.account.FocusChoice.CYCLE)) cycle(out, d);
        return out.toString();
    }

    private static void doses(StringBuilder out, @Nullable List<DosesToday.Dose> doses) {
        if (doses == null || doses.isEmpty()) {
            out.append("No medicines are due today.\n");
            return;
        }
        out.append("Medicines today:\n");
        for (DosesToday.Dose dose : doses) {
            String dosage = dose.dosage() != null && !dose.dosage().trim().isEmpty() ? " " + dose.dosage().trim() : "";
            String status = switch (dose.status()) {
                case TAKEN -> "taken";
                case OVERDUE -> "not taken yet (time passed)";
                case DUE -> "not yet due";
            };
            out.append(dose.time().format(CLOCK)).append(' ').append(dose.name()).append(dosage)
                    .append(": ").append(status).append('\n');
        }
    }

    private static void history(StringBuilder out, Data d) {
        long since = d.now.minusDays(7).atZone(d.zone).toInstant().toEpochMilli();
        Map<String, int[]> counts = new LinkedHashMap<>();
        if (d.history != null) {
            for (MedicationHistory h : d.history) {
                if (h.timestamp < since || h.medName == null || h.action == null) continue;
                int[] c = counts.computeIfAbsent(h.medName, k -> new int[2]);
                if ("TAKEN".equals(h.action)) c[0]++;
                else if ("SKIPPED".equals(h.action)) c[1]++;
            }
        }
        if (counts.isEmpty()) {
            out.append("Medicine history, last 7 days: nothing marked taken or skipped.\n");
            return;
        }
        out.append("Medicine history, last 7 days:\n");
        for (Map.Entry<String, int[]> e : counts.entrySet()) {
            out.append(e.getKey()).append(": taken ").append(e.getValue()[0])
                    .append(", skipped ").append(e.getValue()[1]).append('\n');
        }
    }

    private static void readings(StringBuilder out, Data d) {
        long since = d.now.minusDays(30).atZone(d.zone).toInstant().toEpochMilli();
        Map<String, List<Vital>> byType = new LinkedHashMap<>();
        if (d.vitals != null) {
            List<Vital> recent = new ArrayList<>();
            for (Vital v : d.vitals) {
                if (v.getType() == null || v.getTimestamp() < since) continue;
                // Weight goes with the Weight focus area, the other readings with Heart & BP.
                boolean weight = "Weight".equals(v.getType());
                if (!d.focus.has(weight ? com.vitalflow.app.data.account.FocusChoice.WEIGHT
                        : com.vitalflow.app.data.account.FocusChoice.HEART)) continue;
                recent.add(v);
            }
            recent.sort(Comparator.comparingLong(Vital::getTimestamp).reversed());
            for (Vital v : recent) {
                List<Vital> list = byType.computeIfAbsent(v.getType(), k -> new ArrayList<>());
                if (list.size() < READINGS_PER_TYPE) list.add(v);
            }
        }
        if (byType.isEmpty()) {
            out.append("Readings: none logged in the last 30 days.\n");
            return;
        }
        out.append("Readings (latest first):\n");
        for (Map.Entry<String, List<Vital>> e : byType.entrySet()) {
            List<String> parts = new ArrayList<>();
            for (Vital v : e.getValue()) {
                String value = v.getValue2() != null && !v.getValue2().isEmpty()
                        ? v.getValue1() + "/" + v.getValue2() : v.getValue1();
                String unit = v.getUnit() != null ? " " + v.getUnit() : "";
                String day = Instant.ofEpochMilli(v.getTimestamp()).atZone(d.zone).toLocalDate().format(DAY);
                parts.add(value + unit + " (" + day + ")");
            }
            out.append(e.getKey()).append(": ").append(String.join(", ", parts)).append('\n');
        }
    }

    private static void cycle(StringBuilder out, Data d) {
        CyclePrediction.Glance g = CyclePrediction.glance(d.periods == null ? Collections.emptyList() : d.periods, d.today);
        if (g.day() == null) {
            out.append("Cycle: no period logged.\n");
            return;
        }
        LocalDate lastStart = d.today.minusDays(g.day() - 1);
        out.append("Cycle: day ").append(g.day()).append(", last period started ").append(lastStart.format(DAY));
        if (g.next() != null) out.append(", next expected around ").append(g.next().format(DAY));
        out.append(".\n");
    }
}
