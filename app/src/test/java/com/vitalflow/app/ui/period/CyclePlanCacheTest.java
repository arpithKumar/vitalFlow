package com.vitalflow.app.ui.period;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import com.vitalflow.app.data.entity.PeriodLog;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class CyclePlanCacheTest {

    private static PeriodLog log(String date, boolean flow, int intensity, String symptoms) {
        PeriodLog p = new PeriodLog();
        p.date = date;
        p.isFlow = flow;
        p.flowIntensity = intensity;
        p.symptoms = symptoms;
        return p;
    }

    private static final List<PeriodLog> LOGS = Arrays.asList(
            log("2026-12-01", true, 2, "Cramps"), log("2026-11-30", true, 1, ""));

    @Test
    public void sameDayAndSameLogsReuseThePlan() {
        assertEquals(CyclePlanCache.signature("2026-12-03", LOGS),
                CyclePlanCache.signature("2026-12-03", Arrays.asList(LOGS.get(0), LOGS.get(1))));
    }

    @Test
    public void aNewDayAsksAgain() {
        assertNotEquals(CyclePlanCache.signature("2026-12-03", LOGS), CyclePlanCache.signature("2026-12-04", LOGS));
    }

    @Test
    public void changedLogsAskAgain() {
        List<PeriodLog> changed = Arrays.asList(
                log("2026-12-01", true, 3, "Cramps"), log("2026-11-30", true, 1, ""));
        assertNotEquals(CyclePlanCache.signature("2026-12-03", LOGS), CyclePlanCache.signature("2026-12-03", changed));
        List<PeriodLog> newSymptom = Arrays.asList(
                log("2026-12-01", true, 2, "Cramps, Headache"), log("2026-11-30", true, 1, ""));
        assertNotEquals(CyclePlanCache.signature("2026-12-03", LOGS), CyclePlanCache.signature("2026-12-03", newSymptom));
    }

    @Test
    public void noLogsStillHasASignature() {
        assertEquals(CyclePlanCache.signature("2026-12-03", Collections.emptyList()),
                CyclePlanCache.signature("2026-12-03", null));
    }
}
