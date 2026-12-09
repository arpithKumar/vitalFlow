package com.vitalflow.app.ui.report;

import androidx.annotation.Nullable;

import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.ui.vitals.VitalType;

import java.util.ArrayList;
import java.util.List;

/** The newest reading of each type, in the order the Vitals screen uses (heart rate first). */
final class LatestVitals {

    private LatestVitals() {
    }

    static List<Vital> of(@Nullable List<Vital> vitals) {
        List<Vital> latest = new ArrayList<>();
        if (vitals == null) return latest;
        for (VitalType type : VitalType.values()) {
            Vital newest = null;
            for (Vital v : vitals) {
                if (type.stored.equals(v.getType()) && (newest == null || v.getTimestamp() > newest.getTimestamp())) newest = v;
            }
            if (newest != null) latest.add(newest);
        }
        return latest;
    }
}
