package com.vitalflow.app.ui.period;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.vitalflow.app.data.entity.HealthPlan;
import com.vitalflow.app.data.entity.PeriodLog;

import java.util.List;

/**
 * Keeps today's AI cycle plan, so opening the Cycle tab doesn't ask Gemini again (each request uses
 * the person's daily allowance). A new plan is requested only on a new day or when the period logs
 * change.
 */
final class CyclePlanCache {

    private static final String PREFS = "vital_prefs";
    private static final String KEY_SIGNATURE = "cycle_plan_signature";
    private static final String KEY_PLAN = "cycle_plan_json";

    private CyclePlanCache() {
    }

    /** Identifies the inputs a plan was made from: the day and every log's date, flow and symptoms. */
    static String signature(String today, @Nullable List<PeriodLog> logs) {
        StringBuilder sb = new StringBuilder(today);
        if (logs != null) {
            for (PeriodLog log : logs) {
                sb.append('|').append(log.date).append(',').append(log.isFlow).append(',')
                        .append(log.flowIntensity).append(',').append(log.symptoms);
            }
        }
        return Integer.toHexString(sb.toString().hashCode()) + ":" + sb.length();
    }

    /** The saved plan for these inputs, or null when a new one is needed. */
    @Nullable
    static HealthPlan get(Context context, String signature) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!signature.equals(prefs.getString(KEY_SIGNATURE, null))) return null;
        try {
            return new Gson().fromJson(prefs.getString(KEY_PLAN, null), HealthPlan.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    static void put(Context context, String signature, HealthPlan plan) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_SIGNATURE, signature)
                .putString(KEY_PLAN, new Gson().toJson(plan))
                .apply();
    }
}
