package com.vitalflow.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.vitalflow.app.data.entity.Vital;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

public class HealthConnectVitalsTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final Instant TIME = Instant.parse("2026-12-01T03:15:00Z"); // 08:45 in Kolkata
    private final HealthConnectVitals vitals = new HealthConnectVitals(ZONE);
    private Locale saved;

    @Before
    public void useAThaiPhone() {
        // A Buddhist-calendar locale must not change the stored date.
        saved = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("th-TH-u-ca-buddhist"));
    }

    @After
    public void restoreLocale() {
        Locale.setDefault(saved);
    }

    @Test
    public void bloodPressure_isOneRoundedReadingMarkedAsHealthConnect() {
        Vital v = vitals.bloodPressure("rec-1", TIME, 119.6, 80.2);
        assertEquals("hc:rec-1", v.getId());
        assertEquals("Blood Pressure", v.getType());
        assertEquals("120", v.getValue1());
        assertEquals("80", v.getValue2());
        assertEquals("mmHg", v.getUnit());
        assertEquals("2026-12-01 08:45:00", v.getDate());
        assertEquals(TIME.toEpochMilli(), v.getTimestamp());
        assertEquals(HealthConnectVitals.SOURCE, v.getContextTags());
    }

    @Test
    public void oxygen_isAWholePercentage() {
        Vital v = vitals.oxygen("rec-2", TIME, 97.6);
        assertEquals("Oxygen (SpO2)", v.getType());
        assertEquals("98", v.getValue1());
        assertNull(v.getValue2());
        assertEquals("%", v.getUnit());
    }

    @Test
    public void weight_keepsOneDecimalOnlyWhenNeeded() {
        assertEquals("72.5", vitals.weight("rec-3", TIME, 72.46).getValue1());
        assertEquals("70", vitals.weight("rec-4", TIME, 70.01).getValue1());
        assertEquals("kg", vitals.weight("rec-4", TIME, 70.01).getUnit());
    }

    @Test
    public void dailyHeartRate_isOneEntryPerDay() {
        Vital morning = vitals.dailyHeartRate(LocalDate.of(2026, 12, 1), 71, TIME);
        Vital evening = vitals.dailyHeartRate(LocalDate.of(2026, 12, 1), 74, TIME.plusSeconds(36000));
        assertEquals(morning.getId(), evening.getId());
        assertEquals("74", evening.getValue1());
        assertEquals("Heart Rate", evening.getType());
    }
}
