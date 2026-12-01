package com.vitalflow.app.utils;

import com.vitalflow.app.data.entity.Vital;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Turns Health Connect readings into Vitals entries. Each entry's id comes from the reading, so
 * importing the same reading again replaces it instead of adding a duplicate.
 */
public final class HealthConnectVitals {

    /** Shown as the entry's context, so imported readings can be told apart from typed ones. */
    public static final String SOURCE = "Health Connect";

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

    private final ZoneId zone;

    public HealthConnectVitals(ZoneId zone) {
        this.zone = zone;
    }

    public Vital bloodPressure(String recordId, Instant time, double systolic, double diastolic) {
        return entry("hc:" + recordId, "Blood Pressure", whole(systolic), whole(diastolic), "mmHg", time);
    }

    public Vital oxygen(String recordId, Instant time, double percent) {
        return entry("hc:" + recordId, "Oxygen (SpO2)", whole(percent), null, "%", time);
    }

    public Vital weight(String recordId, Instant time, double kilograms) {
        String kg = BigDecimal.valueOf(kilograms).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        return entry("hc:" + recordId, "Weight", kg, null, "kg", time);
    }

    /** Today's average heart rate: one entry per day, updated as the day goes on. */
    public Vital dailyHeartRate(LocalDate day, long bpm, Instant now) {
        return entry("hc:hr:" + day, "Heart Rate", String.valueOf(bpm), null, "bpm", now);
    }

    private Vital entry(String id, String type, String value1, String value2, String unit, Instant time) {
        Vital v = new Vital(type, value1, value2, unit, DATE.format(time.atZone(zone)), time.toEpochMilli(), SOURCE, null);
        v.setId(id);
        return v;
    }

    private static String whole(double value) {
        return String.valueOf(Math.round(value));
    }
}
