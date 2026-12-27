package com.vitalflow.app.ui.chatbot;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.Vital;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;

/** What a typed chat message carries so the assistant can answer about the person's own logs. */
public class ChatLogsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);
    private static final LocalDateTime NOW = TODAY.atTime(18, 0);

    private static ChatLogs.Data data() {
        ChatLogs.Data d = new ChatLogs.Data();
        d.today = TODAY;
        d.now = NOW;
        d.zone = ZoneId.of("UTC");
        return d;
    }

    private static MedicationHistory history(String name, String action, LocalDateTime when) {
        MedicationHistory h = new MedicationHistory("id-" + name, name, action);
        h.timestamp = when.atZone(ZoneId.of("UTC")).toInstant().toEpochMilli();
        return h;
    }

    private static Vital vital(String type, String v1, String v2, String unit, LocalDateTime when) {
        Vital v = new Vital(type, v1, v2, unit, when.toString().replace('T', ' ') + ":00",
                when.atZone(ZoneId.of("UTC")).toInstant().toEpochMilli(), null, null);
        v.setId(type + when);
        return v;
    }

    @Test
    public void mood_loggedToday_isIncluded() {
        ChatLogs.Data d = data();
        d.week = Collections.singletonList(new DailyHealth("2026-12-16", 750, 2000, 0, "0h 0m", 4));
        String text = ChatLogs.text(d);
        assertTrue(text, text.contains("mood 4 of 5"));
        assertTrue(text, text.contains("water 750 of 2000 ml"));
    }

    @Test
    public void todaysDoses_namedWithTheirStatus() {
        ChatLogs.Data d = data();
        d.doses = Arrays.asList(
                new DosesToday.Dose("Metformin", "500 mg", LocalTime.of(8, 0), DosesToday.Status.TAKEN),
                new DosesToday.Dose("Atorvastatin", "10 mg", LocalTime.of(21, 0), DosesToday.Status.DUE));
        String text = ChatLogs.text(d);
        assertTrue(text, text.contains("08:00 Metformin 500 mg: taken"));
        assertTrue(text, text.contains("21:00 Atorvastatin 10 mg: not yet due"));
    }

    @Test
    public void medicineHistory_countsTakenAndSkippedInTheLastSevenDays() {
        ChatLogs.Data d = data();
        d.history = Arrays.asList(
                history("Metformin", "TAKEN", NOW.minusDays(1)),
                history("Metformin", "TAKEN", NOW.minusDays(2)),
                history("Metformin", "SKIPPED", NOW.minusDays(3)),
                history("Metformin", "TAKEN", NOW.minusDays(9))); // too old
        String text = ChatLogs.text(d);
        assertTrue(text, text.contains("Metformin: taken 2, skipped 1"));
    }

    @Test
    public void readings_latestFirstPerType_upToThree() {
        ChatLogs.Data d = data();
        d.vitals = Arrays.asList(
                vital("Heart Rate", "70", null, "bpm", NOW.minusDays(4)),
                vital("Heart Rate", "72", null, "bpm", NOW.minusDays(3)),
                vital("Heart Rate", "74", null, "bpm", NOW.minusDays(2)),
                vital("Heart Rate", "76", null, "bpm", NOW.minusDays(1)),
                vital("Blood Pressure", "121", "79", "mmHg", NOW.minusDays(1)));
        String text = ChatLogs.text(d);
        assertTrue(text, text.contains("Heart Rate: 76 bpm (Tue 15 Dec), 74 bpm (Mon 14 Dec), 72 bpm (Sun 13 Dec)"));
        assertFalse(text, text.contains("70 bpm"));
        assertTrue(text, text.contains("Blood Pressure: 121/79 mmHg"));
    }

    @Test
    public void cycle_dayAndNextPeriod() {
        ChatLogs.Data d = data();
        d.periods = Arrays.asList(
                new PeriodLog("2026-11-17", true, 2, ""), new PeriodLog("2026-11-18", true, 2, ""),
                new PeriodLog("2026-10-20", true, 2, ""));
        String text = ChatLogs.text(d);
        assertTrue(text, text.contains("Cycle: day 30"));
        assertTrue(text, text.contains("last period started Tue 17 Nov"));
    }

    @Test
    public void nothingLogged_saysSoInsteadOfLeavingGaps() {
        String text = ChatLogs.text(data());
        assertTrue(text, text.contains("No medicines are due today."));
        assertTrue(text, text.contains("Readings: none logged in the last 30 days."));
        assertTrue(text, text.contains("Cycle: no period logged."));
    }

    @Test
    public void noAccountDetails() {
        // The data holds no name or email at all; this guards against someone adding them.
        for (java.lang.reflect.Field f : ChatLogs.Data.class.getDeclaredFields()) {
            String n = f.getName().toLowerCase(java.util.Locale.ROOT);
            assertFalse(n, n.contains("name") || n.contains("email") || n.contains("account"));
        }
    }

    @Test
    public void areasNotInFocus_areNotSent() {
        ChatLogs.Data d = data();
        d.focus = com.vitalflow.app.data.account.FocusChoice.parse("Weight");
        d.week = Collections.singletonList(new DailyHealth("2026-12-16", 750, 2000, 4200, "7h 0m", 4));
        d.doses = Collections.singletonList(
                new DosesToday.Dose("Metformin", "500 mg", LocalTime.of(8, 0), DosesToday.Status.TAKEN));
        d.history = Collections.singletonList(history("Metformin", "TAKEN", NOW.minusDays(1)));
        d.vitals = Arrays.asList(vital("Weight", "71.5", null, "kg", NOW.minusDays(1)),
                vital("Blood Pressure", "124", "82", "mmHg", NOW.minusDays(1)));
        d.periods = Collections.singletonList(new PeriodLog("2026-12-10", true, 2, null));
        String text = ChatLogs.text(d);
        assertFalse(text, text.contains("Metformin"));
        assertFalse(text, text.contains("Cycle"));
        assertFalse(text, text.contains("Blood Pressure"));
        assertFalse(text, text.contains("steps"));
        assertFalse(text, text.contains("sleep"));
        assertTrue(text, text.contains("Weight: 71.5 kg"));
        assertTrue(text, text.contains("water 750 of 2000 ml"));
        assertTrue(text, text.contains("mood 4 of 5"));
    }
}
