package com.vitalflow.app.ui.fitness;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.vitalflow.app.R;
import com.vitalflow.app.data.fitness.RestClock;
import com.vitalflow.app.utils.NotificationChannels;
import com.vitalflow.app.utils.NotificationHelper;

/**
 * The rest between sets, kept across the app closing. While the workout screen is in view it shows the
 * countdown itself; away from it, an ongoing notification shows it (+30 s, Skip) and an alarm buzzes
 * when the rest is over. The lock screen only says "Workout in progress".
 */
public final class RestTimer {

    private static final String PREFS = "workout_rest";
    static final int NOTIF_ID = 7_301;
    static final int NOTIF_OVER_ID = 7_302;
    private static final int REQ_ALARM = 7_310;
    private static final int REQ_PLUS = 7_311;
    private static final int REQ_SKIP = 7_312;
    private static final int REQ_OPEN = 7_313;

    private RestTimer() {
    }

    /** What to show: the workout and what comes next ("Squat, set 3"). */
    public record State(String workoutId, String workoutName, long startedAt, @Nullable RestClock rest,
                        String nextExercise, int nextSet, long totalMs, long pausedMs) {

        /** A rest paused in the focus view (the clock stands still until it's resumed). */
        public boolean paused() {
            return pausedMs > 0;
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    @Nullable
    public static State state(Context c) {
        SharedPreferences p = prefs(c);
        String id = p.getString("workout", null);
        if (id == null) return null;
        long ends = p.getLong("ends", 0);
        return new State(id, p.getString("name", ""), p.getLong("started", 0), ends > 0 ? new RestClock(ends) : null,
                p.getString("next", ""), p.getInt("next_set", 1), p.getLong("total", 0), p.getLong("paused", 0));
    }

    /** The workout the timer belongs to (called when the workout screen opens). */
    public static void workout(Context c, String workoutId, String name, long startedAt) {
        SharedPreferences p = prefs(c);
        if (!workoutId.equals(p.getString("workout", null))) p.edit().clear().apply();
        p.edit().putString("workout", workoutId).putString("name", name).putLong("started", startedAt).apply();
    }

    public static void start(Context c, int seconds, String nextExercise, int nextSet) {
        prefs(c).edit().putLong("ends", RestClock.start(seconds, System.currentTimeMillis()).endsAt())
                .putLong("total", seconds * 1000L).putLong("paused", 0)
                .putString("next", nextExercise).putInt("next_set", nextSet).apply();
    }

    public static void plus30(Context c) {
        State s = state(c);
        long now = System.currentTimeMillis();
        if (s != null && s.paused()) {
            prefs(c).edit().putLong("paused", s.pausedMs() + 30_000).putLong("total", s.totalMs() + 30_000).apply();
            return;
        }
        RestClock clock = s != null && s.rest() != null ? s.rest() : RestClock.start(0, now);
        long left = Math.max(0, clock.endsAt() - now);
        long total = s != null && clock.running(now) ? s.totalMs() : left;
        prefs(c).edit().putLong("ends", clock.plus(30, now).endsAt()).putLong("total", total + 30_000).apply();
    }

    public static void skip(Context c) {
        prefs(c).edit().putLong("ends", 0).putLong("paused", 0).apply();
    }

    /** Stops the rest clock where it is (focus view); {@link #resume} starts it again. */
    public static void pause(Context c) {
        State s = state(c);
        long now = System.currentTimeMillis();
        if (s == null || s.rest() == null || !s.rest().running(now)) return;
        prefs(c).edit().putLong("paused", s.rest().endsAt() - now).putLong("ends", 0).apply();
    }

    public static void resume(Context c) {
        State s = state(c);
        if (s == null || !s.paused()) return;
        prefs(c).edit().putLong("ends", System.currentTimeMillis() + s.pausedMs()).putLong("paused", 0).apply();
    }

    /** The workout ended or was thrown away. */
    public static void clear(Context c) {
        prefs(c).edit().clear().apply();
        away(c, false);
        NotificationManagerCompat.from(c).cancel(NOTIF_OVER_ID);
    }

    // ---- Away from the workout screen ----

    /** Leaving the workout screen shows the notification and sets the alarm; coming back removes both. */
    public static void away(Context c, boolean away) {
        AlarmManager alarms = c.getSystemService(AlarmManager.class);
        PendingIntent over = broadcast(c, RestActionReceiver.ACTION_OVER, REQ_ALARM);
        if (alarms != null) alarms.cancel(over);
        if (!away) {
            NotificationManagerCompat.from(c).cancel(NOTIF_ID);
            return;
        }
        State s = state(c);
        if (s == null) return;
        long now = System.currentTimeMillis();
        boolean resting = s.rest() != null && s.rest().running(now);
        if (resting && alarms != null) {
            long at = SystemClock.elapsedRealtime() + (s.rest().endsAt() - now);
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, over);
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, over);
            }
        }
        NotificationHelper.post(c, NOTIF_ID, ongoing(c, s, resting));
    }

    private static NotificationCompat.Builder ongoing(Context c, State s, boolean resting) {
        NotificationCompat.Builder hidden = NotificationHelper.lumen(c, NotificationChannels.WORKOUT.id, R.color.lumen_hue_green)
                .setContentTitle(c.getString(R.string.notif_workout_going));
        NotificationCompat.Builder b = NotificationHelper.lumen(c, NotificationChannels.WORKOUT.id, R.color.lumen_hue_green)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(hidden.build())
                .setContentIntent(NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_WORKOUT, REQ_OPEN))
                .addAction(0, c.getString(R.string.notif_workout_open),
                        NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_WORKOUT, REQ_OPEN));
        if (resting && s.rest() != null) {
            b.setContentTitle(c.getString(R.string.notif_rest_title))
                    .setContentText(c.getString(R.string.notif_rest_next, s.nextExercise(), s.nextSet()))
                    .setWhen(s.rest().endsAt())
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .addAction(0, c.getString(R.string.notif_rest_more), broadcast(c, RestActionReceiver.ACTION_PLUS, REQ_PLUS))
                    .addAction(0, c.getString(R.string.notif_rest_skip), broadcast(c, RestActionReceiver.ACTION_SKIP, REQ_SKIP));
        } else {
            b.setContentTitle(c.getString(R.string.notif_workout_going))
                    .setContentText(s.workoutName())
                    .setWhen(s.startedAt())
                    .setUsesChronometer(true);
        }
        return b;
    }

    /** The alarm went off: buzz "Rest over", and the ongoing notification goes back to the workout. */
    static void restOver(Context c) {
        State s = state(c);
        if (s == null) return;
        skip(c);
        NotificationHelper.post(c, NOTIF_OVER_ID, NotificationHelper.lumen(c, NotificationChannels.REST_OVER.id, R.color.lumen_hue_green)
                .setContentTitle(c.getString(R.string.notif_rest_over))
                .setContentText(c.getString(R.string.notif_rest_over_text, s.nextExercise(), s.nextSet()))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(NotificationHelper.lumen(c, NotificationChannels.REST_OVER.id, R.color.lumen_hue_green)
                        .setContentTitle(c.getString(R.string.notif_rest_over)).build())
                .setTimeoutAfter(60_000)
                .setAutoCancel(true)
                .setContentIntent(NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_WORKOUT, REQ_OPEN)));
        away(c, true);
    }

    private static PendingIntent broadcast(Context c, String action, int request) {
        Intent i = new Intent(c, RestActionReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(c, request, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
