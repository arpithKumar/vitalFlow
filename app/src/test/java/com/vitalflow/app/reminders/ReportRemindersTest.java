package com.vitalflow.app.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.List;

public class ReportRemindersTest {

    // 2026-12-06 is a Sunday; 2026-12-01 is the 1st.
    private static final LocalDate SUN = LocalDate.parse("2026-12-06");

    private static List<ReportReminders.Due> due(LocalDate day, String lastWeek, String lastMonth) {
        return ReportReminders.due(day, lastWeek, lastMonth, true, true);
    }

    @Test
    public void weekly_isDueOnSunday() {
        assertEquals(List.of(new ReportReminders.Due(ReportReminders.Kind.WEEKLY, "2026-12-06")), due(SUN, "", ""));
    }

    @Test
    public void weekly_catchesUpOnMonday_onlyIfSundayWasMissed() {
        LocalDate mon = SUN.plusDays(1);
        assertEquals(List.of(new ReportReminders.Due(ReportReminders.Kind.WEEKLY, "2026-12-06")), due(mon, "", ""));
        assertTrue(due(mon, "2026-12-06", "").isEmpty());
    }

    @Test
    public void weekly_isNotDueMidWeek() {
        assertTrue(due(SUN.plusDays(3), "", "2026-12").isEmpty());
    }

    @Test
    public void monthly_isDueOnTheFirstDaysOnce() {
        LocalDate first = LocalDate.parse("2026-12-01"); // a Tuesday
        assertEquals(List.of(new ReportReminders.Due(ReportReminders.Kind.MONTHLY, "2026-12")), due(first, "", ""));
        assertTrue(due(first.plusDays(1), "", "2026-12").isEmpty());
        assertTrue(due(LocalDate.parse("2026-12-04"), "", "").isEmpty());
    }

    @Test
    public void bothCanBeDueTogether() {
        LocalDate sundayFirst = LocalDate.parse("2026-11-01"); // a Sunday and the 1st
        assertEquals(2, due(sundayFirst, "", "").size());
    }

    @Test
    public void switchedOff_nothingIsDue() {
        assertTrue(ReportReminders.due(SUN, "", "", false, false).isEmpty());
    }

    @Test
    public void choice_mapsToTheTwoReminders_andBack() {
        for (ReportReminders.Choice c : ReportReminders.Choice.values()) {
            assertEquals(c, ReportReminders.Choice.of(c.weekly, c.monthly));
        }
        assertTrue(ReportReminders.Choice.BOTH.weekly && ReportReminders.Choice.BOTH.monthly);
        assertEquals(ReportReminders.Choice.OFF, ReportReminders.Choice.of(false, false));
    }
}
