package com.vitalflow.app.ui.lumen;

/** Round values for a chart's side scale (60, 80, 100), inside the chart's range. */
public final class ChartScale {

    private static final float[] STEPS = {1, 2, 2.5f, 5};

    private ChartScale() {
    }

    /** About {@code count} round values from {@code lo} to {@code hi}, lowest first. */
    public static float[] ticks(float lo, float hi, int count) {
        if (hi <= lo) return new float[]{Math.round(lo)};
        float raw = (hi - lo) / Math.max(1, count);
        float magnitude = (float) Math.pow(10, Math.floor(Math.log10(raw)));
        float step = STEPS[STEPS.length - 1] * magnitude;
        for (float s : STEPS) {
            if (s * magnitude >= raw) {
                step = s * magnitude;
                break;
            }
        }
        float first = (float) Math.ceil(lo / step) * step;
        int n = 0;
        for (float v = first; v <= hi + 1e-4f; v += step) n++;
        float[] ticks = new float[n];
        for (int i = 0; i < n; i++) ticks[i] = first + i * step;
        return ticks;
    }
}
