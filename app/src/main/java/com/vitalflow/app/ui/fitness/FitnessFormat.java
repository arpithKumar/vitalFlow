package com.vitalflow.app.ui.fitness;

import android.content.Context;
import android.text.format.DateFormat;

import com.vitalflow.app.R;
import com.vitalflow.app.data.fitness.Units;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.utils.Bidi;

import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/** How Fitness writes weights, times and dates (numbers wrapped for right-to-left text). */
public final class FitnessFormat {

    private FitnessFormat() {
    }

    /** "72.5 kg" / "160 lb" from kg. */
    public static String weight(Context context, double kg, String units) {
        String number = number(Units.show(kg, units));
        return Bidi.wrap(context.getString(Units.LB.equals(units) ? R.string.fitness_lb : R.string.fitness_kg, number));
    }

    /** The number alone, up to one decimal ("72.5", "70"). */
    public static String number(double value) {
        NumberFormat f = NumberFormat.getNumberInstance();
        f.setMaximumFractionDigits(1);
        f.setMinimumFractionDigits(0);
        return f.format(Math.round(value * 10) / 10.0);
    }

    /** Parses a typed weight ("72,5" or "72.5"); -1 when it isn't a number. */
    public static double parse(String text) {
        try {
            return Double.parseDouble(text.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** "1:30" for seconds. */
    public static String clock(long seconds) {
        long s = Math.max(0, seconds);
        return Bidi.wrap(s >= 3600
                ? String.format(Locale.getDefault(), "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
                : String.format(Locale.getDefault(), "%d:%02d", s / 60, s % 60));
    }

    public static String minutes(Context context, long minutes) {
        return Bidi.wrap(context.getString(R.string.fitness_minutes, (int) minutes));
    }

    /** "45 min", or "2 h 5 min" from an hour up. */
    public static String duration(Context context, long minutes) {
        if (minutes < 60) return context.getString(R.string.fitness_minutes, (int) minutes);
        return context.getString(R.string.report_hours_minutes, (int) (minutes / 60), (int) (minutes % 60));
    }

    public static LocalDate day(long millis) {
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    /** "Today", "Fri" within the week, else "21 Dec". */
    public static String when(Context context, long millis) {
        LocalDate d = day(millis);
        LocalDate today = LocalDate.now();
        if (d.equals(today)) return context.getString(R.string.fitness_today);
        if (ChronoUnit.DAYS.between(d, today) < 7) {
            return d.getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault());
        }
        String pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), d.getYear() == today.getYear() ? "dMMM" : "dMMMy");
        return Bidi.wrap(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(d));
    }

    public static String time(Context context, long millis) {
        return Bidi.wrap(DateFormat.getTimeFormat(context).format(new java.util.Date(millis)));
    }

    public static String fullDate(long millis) {
        return Bidi.wrap(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()).format(day(millis)));
    }

    /** "Fri · 52 min · 18 sets" / "Fri · 30 min · 5.2 km". */
    public static String line(Context context, Workout w, int sets) {
        String what;
        if (w.fromHealthConnect()) {
            what = w.distanceM > 0 ? Bidi.wrap(context.getString(R.string.fitness_km, number(w.distanceM / 1000)))
                    : minutes(context, w.minutes());
            if (w.distanceM > 0) what = minutes(context, w.minutes()) + " · " + what;
        } else {
            what = minutes(context, w.minutes()) + " · "
                    + context.getResources().getQuantityString(R.plurals.fitness_sets, sets, sets);
        }
        return context.getString(R.string.fitness_line, when(context, w.startedAt), what);
    }
}
