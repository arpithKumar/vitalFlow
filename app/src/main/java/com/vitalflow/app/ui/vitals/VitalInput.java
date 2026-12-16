package com.vitalflow.app.ui.vitals;

import androidx.annotation.Nullable;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** What the person typed in New reading, checked against what a real reading can be. */
public final class VitalInput {

    /** The DIASTOLIC_ errors belong to the second (lower) blood pressure number. */
    public enum Error { NONE, EMPTY, NOT_A_NUMBER, OUT_OF_RANGE, DIASTOLIC_MISSING, DIASTOLIC_OUT_OF_RANGE, DIASTOLIC_NOT_LOWER }

    /** {@code value1}/{@code value2} are tidy text to save ("72", "64.3"); null when refused. */
    public record Result(Error error, @Nullable String value1, @Nullable String value2) {
        static Result refused(Error e) {
            return new Result(e, null, null);
        }
    }

    private VitalInput() {
    }

    public static Result check(VitalType type, @Nullable CharSequence first, @Nullable CharSequence second) {
        String a = clean(first);
        if (a.isEmpty()) return Result.refused(Error.EMPTY);
        switch (type) {
            case HEART_RATE:
                return whole(a, 20, 250);
            case SPO2:
                return whole(a, 50, 100);
            case WEIGHT: {
                BigDecimal kg = decimal(a);
                if (kg == null) return Result.refused(Error.NOT_A_NUMBER);
                if (kg.compareTo(BigDecimal.ONE) < 0 || kg.compareTo(BigDecimal.valueOf(400)) > 0) {
                    return Result.refused(Error.OUT_OF_RANGE);
                }
                return new Result(Error.NONE, kg.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(), null);
            }
            case BLOOD_PRESSURE:
            default: {
                Result systolic = whole(a, 50, 260);
                if (systolic.error() != Error.NONE) return systolic;
                String b = clean(second);
                if (b.isEmpty()) return Result.refused(Error.DIASTOLIC_MISSING);
                Result diastolic = whole(b, 30, 160);
                if (diastolic.error() != Error.NONE) return Result.refused(Error.DIASTOLIC_OUT_OF_RANGE);
                if (Integer.parseInt(diastolic.value1()) >= Integer.parseInt(systolic.value1())) {
                    return Result.refused(Error.DIASTOLIC_NOT_LOWER);
                }
                return new Result(Error.NONE, systolic.value1(), diastolic.value1());
            }
        }
    }

    private static Result whole(String text, int min, int max) {
        if (text.length() > 4 || !text.matches("\\d+")) return Result.refused(Error.NOT_A_NUMBER);
        int v = Integer.parseInt(text);
        if (v < min || v > max) return Result.refused(Error.OUT_OF_RANGE);
        return new Result(Error.NONE, String.valueOf(v), null);
    }

    @Nullable
    private static BigDecimal decimal(String text) {
        String t = text.replace(',', '.');
        if (t.length() > 7 || !t.matches("\\d+(\\.\\d+)?")) return null;
        return new BigDecimal(t);
    }

    private static String clean(@Nullable CharSequence text) {
        return text == null ? "" : text.toString().trim();
    }
}
