package com.vitalflow.app.utils;

import java.util.Arrays;
import java.util.OptionalDouble;

/** Averages over days that have a value, so a day without a log doesn't count as zero. */
public final class LoggedAverage {

    private LoggedAverage() {
    }

    /** The mean of the values above zero; empty when nothing was logged. */
    public static OptionalDouble of(double[] values) {
        return Arrays.stream(values).filter(v -> v > 0).average();
    }
}
