package com.vitalflow.app.utils;

import android.util.Log;

import androidx.annotation.Nullable;

import com.vitalflow.app.BuildConfig;

/**
 * The app's logging. Errors are written to the phone's log and, when the user has opted in to
 * crash reports, sent as a report. A report carries only our fixed description, the error's type
 * and where it happened: an error's own text can contain personal or health data (a medication
 * name, part of an AI reply), so it is never sent.
 */
public final class AppLog {

    /** Sends a report; set once at app start (see VitalFlowApp). */
    public interface Reporter {
        void report(Throwable cleaned);
    }

    @Nullable private static volatile Reporter reporter;

    private AppLog() {
    }

    public static void install(@Nullable Reporter r) {
        reporter = r;
    }

    /** Something failed that the user may notice: logged, and reported if they opted in. */
    public static void error(String tag, String what, @Nullable Throwable error) {
        Log.e(tag, what, error);
        Reporter r = reporter;
        if (r != null && error != null) {
            try {
                r.report(forReport(tag, what, error));
            } catch (RuntimeException reportFailed) {
                Log.w(tag, "Report not sent", reportFailed);
            }
        }
    }

    /** Expected trouble the app handles (offline, a missing optional value): logged only. */
    public static void warn(String tag, String what, @Nullable Throwable error) {
        Log.w(tag, what, error);
    }

    public static void warn(String tag, String what) {
        Log.w(tag, what);
    }

    /** Only in debug builds. */
    public static void debug(String tag, String message) {
        if (BuildConfig.DEBUG) Log.d(tag, message);
    }

    /** What a report contains: description, error types and the stack trace; no error text. */
    static Throwable forReport(String tag, String what, Throwable error) {
        StringBuilder types = new StringBuilder(error.getClass().getName());
        Throwable cause = error.getCause();
        for (int depth = 0; cause != null && cause != error && depth < 5; depth++) {
            types.append(" caused by ").append(cause.getClass().getName());
            cause = cause.getCause();
        }
        Throwable cleaned = new LoggedError(tag + ": " + what + " (" + types + ")");
        cleaned.setStackTrace(error.getStackTrace());
        return cleaned;
    }

    /** The cleaned error sent in a report. */
    static final class LoggedError extends Exception {
        LoggedError(String message) {
            super(message);
        }
    }
}
