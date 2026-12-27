package com.vitalflow.app.data.fitness;

/** The rest between sets: when it ends (ms since 1970). */
public record RestClock(long endsAt) {

    public static RestClock start(int seconds, long now) {
        return new RestClock(now + seconds * 1000L);
    }

    public boolean running(long now) {
        return now < endsAt;
    }

    /** Whole seconds left, rounded up (0 once over). */
    public long secondsLeft(long now) {
        return Math.max(0, (endsAt - now + 999) / 1000);
    }

    /** +30 s: from the end, or from now if it is already over. */
    public RestClock plus(int seconds, long now) {
        return new RestClock(Math.max(endsAt, now) + seconds * 1000L);
    }

    /** How much of the rest is left, 0–1, out of {@code totalMs} (unknown total: full). */
    public float shareLeft(long totalMs, long now) {
        if (totalMs <= 0) return 1f;
        return Math.max(0f, Math.min(1f, (endsAt - now) / (float) totalMs));
    }

    /** The last 3 seconds: the ring turns coral and pulses. */
    public boolean finalSeconds(long now) {
        return running(now) && endsAt - now <= 3000;
    }
}
