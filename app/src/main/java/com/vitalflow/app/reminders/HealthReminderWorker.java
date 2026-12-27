package com.vitalflow.app.reminders;

import com.vitalflow.app.data.people.Person;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.ui.home.Trend;
import com.vitalflow.app.utils.HealthConnectManager;
import com.vitalflow.app.R;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.ui.chatbot.DosesToday;
import com.vitalflow.app.ui.vitals.VitalType;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.NotificationChannels;
import com.vitalflow.app.utils.NotificationHelper;
import com.vitalflow.app.widget.WidgetEntryPoint;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.List;

import dagger.hilt.android.EntryPointAccessors;

/**
 * One daily check for one health reminder ({@link HealthReminders.Slot}): works out with
 * {@link HealthNudges} whether it is due and sends it, at most once per event. Details stay off the
 * lock screen.
 */
public class HealthReminderWorker extends Worker {

    private static final String TAG = "HealthReminders";
    static final int ID_CYCLE = 4501;
    static final int ID_DOSES = 4502;
    static final int ID_READINGS = 4503;
    static final int ID_SLEEP = 4504;

    public HealthReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        HealthReminders.Slot slot;
        try {
            slot = HealthReminders.Slot.valueOf(getInputData().getString(HealthReminders.SLOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            return Result.success();
        }
        if (!HealthReminders.isOn(c, slot)) return Result.success();
        // An area turned off in Settings › Focus areas has no reminders (its logs are kept).
        if (!FocusReminders.allowed(slot, com.vitalflow.app.data.account.FocusAreas.read(c))) return Result.success();
        AppDao dao = EntryPointAccessors.fromApplication(c, WidgetEntryPoint.class).getAppDao();
        try {
            switch (slot) {
                case CYCLE -> cycle(c, dao);
                case DOSES -> doses(c, dao);
                case READINGS -> readings(c, dao);
                case SLEEP -> sleep(c, dao);
            }
        } catch (RuntimeException e) {
            AppLog.error(TAG, "Health reminder not checked", e);
        }
        return Result.success();
    }

    private static void cycle(Context c, AppDao dao) {
        HealthNudges.Cycle due = HealthNudges.cycle(LocalDate.now(), dao.getAllLogsSync(Person.YOU).blockingGet(),
                HealthReminders.fertileOn(c));
        SharedPreferences prefs = HealthReminders.prefs(c);
        if (due == null || due.key().equals(prefs.getString(HealthReminders.KEY_CYCLE_LAST, ""))) return;
        String date = due.expected().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM));
        PendingIntent open = NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_PERIOD, ID_CYCLE);
        NotificationCompat.Builder b = base(c, R.color.lumen_hue_magenta, open);
        switch (due.kind()) {
            case COMING -> b.setContentTitle(c.getString(R.string.notif_cycle_coming_title))
                    .setContentText(c.getString(R.string.notif_cycle_coming_body, date))
                    .addAction(0, c.getString(R.string.notif_cycle_log), HealthReminderReceiver.logPeriod(c))
                    .addAction(0, c.getString(R.string.notif_cycle_open), open);
            case TODAY -> b.setContentTitle(c.getString(R.string.notif_cycle_today_title))
                    .setContentText(c.getString(R.string.notif_cycle_today_body))
                    .addAction(0, c.getString(R.string.notif_cycle_started), HealthReminderReceiver.logPeriod(c))
                    .addAction(0, c.getString(R.string.notif_not_yet), HealthReminderReceiver.dismiss(c, ID_CYCLE));
            case LATE -> b.setContentTitle(c.getString(R.string.notif_cycle_late_title))
                    .setContentText(c.getString(R.string.notif_cycle_late_body))
                    .addAction(0, c.getString(R.string.notif_cycle_log), HealthReminderReceiver.logPeriod(c))
                    .addAction(0, c.getString(R.string.notif_not_yet), HealthReminderReceiver.dismiss(c, ID_CYCLE));
            case FERTILE -> b.setContentTitle(c.getString(R.string.notif_cycle_fertile_title))
                    .setContentText(c.getString(R.string.notif_cycle_fertile_body))
                    .addAction(0, c.getString(R.string.notif_cycle_open), open);
        }
        NotificationHelper.post(c, ID_CYCLE, b);
        prefs.edit().putString(HealthReminders.KEY_CYCLE_LAST, due.key()).apply();
    }

    private static void doses(Context c, AppDao dao) {
        String today = LocalDate.now().toString();
        SharedPreferences prefs = HealthReminders.prefs(c);
        if (today.equals(prefs.getString(HealthReminders.KEY_DOSES_LAST, ""))) return;
        List<Medication> meds = dao.getMedicationsSync(Person.YOU).blockingGet();
        List<DosesToday.Dose> left = HealthNudges.dosesLeft(DosesToday.of(meds, LocalDateTime.now()));
        if (left.isEmpty()) return;
        DateTimeFormatter clock = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT);
        List<String> parts = new ArrayList<>();
        for (DosesToday.Dose d : left) parts.add(d.name() + " " + d.time().format(clock));
        PendingIntent open = NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_MEDS, ID_DOSES);
        NotificationHelper.post(c, ID_DOSES, base(c, R.color.lumen_hue_violet, open)
                .setContentTitle(c.getResources().getQuantityString(R.plurals.notif_doses_left_title, left.size(), left.size()))
                .setContentText(String.join(" · ", parts))
                .addAction(0, c.getString(R.string.notif_doses_open), open));
        prefs.edit().putString(HealthReminders.KEY_DOSES_LAST, today).apply();
    }

    private static void readings(Context c, AppDao dao) {
        LocalDate today = LocalDate.now();
        List<String> due = HealthNudges.readingsDue(dao.getVitalsSync(Person.YOU).blockingGet(),
                FocusReminders.readingTypes(HealthReminders.readingTypes(c),
                        com.vitalflow.app.data.account.FocusAreas.read(c)), today, ZoneId.systemDefault());
        if (due.isEmpty()) return;
        // At most once a week while a reading is missing.
        String week = today.get(IsoFields.WEEK_BASED_YEAR) + "-" + today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
                + ":" + String.join(",", due);
        SharedPreferences prefs = HealthReminders.prefs(c);
        if (week.equals(prefs.getString(HealthReminders.KEY_READINGS_LAST, ""))) return;
        List<String> names = new ArrayList<>();
        for (String stored : due) {
            VitalType t = VitalType.of(stored);
            names.add(t != null ? c.getString(t.inSentence) : stored);
        }
        String what = names.size() == 1 ? names.get(0)
                : c.getString(R.string.notif_reading_and, String.join(", ", names.subList(0, names.size() - 1)),
                names.get(names.size() - 1));
        PendingIntent open = NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_VITALS, ID_READINGS);
        NotificationHelper.post(c, ID_READINGS, base(c, R.color.lumen_hue_rose, open)
                .setContentTitle(c.getString(R.string.notif_reading_title, what))
                .setContentText(c.getString(R.string.notif_reading_body))
                .addAction(0, c.getString(R.string.notif_reading_log), open)
                .addAction(0, c.getString(R.string.notif_later), HealthReminderReceiver.dismiss(c, ID_READINGS)));
        prefs.edit().putString(HealthReminders.KEY_READINGS_LAST, week).apply();
    }

    /** Asks about last night when it isn't logged here or in Health Connect; once a day at most. */
    private static void sleep(Context c, AppDao dao) {
        LocalDate today = LocalDate.now();
        SharedPreferences prefs = HealthReminders.prefs(c);
        if (today.toString().equals(prefs.getString(HealthReminders.KEY_SLEEP_LAST, ""))) return;
        DailyHealth day = dao.getDailyHealthSync(Person.YOU, today.toString()).blockingGet();
        if (day != null && Trend.sleepMinutes(day.getSleepDuration()) > 0) return;
        // Health Connect may have the night before Home reads it.
        java.time.Instant now = java.time.Instant.now();
        Long fromHc = new HealthConnectManager(c).readSleepMinutesBlocking(now.minus(java.time.Duration.ofHours(16)), now);
        if (fromHc != null && fromHc > 0) return;
        PendingIntent open = NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_SLEEP, ID_SLEEP);
        NotificationHelper.post(c, ID_SLEEP, base(c, R.color.lumen_hue_amber, open)
                .setContentTitle(c.getString(R.string.notif_sleep_title))
                .setContentText(c.getString(R.string.notif_sleep_body))
                .addAction(0, c.getString(R.string.notif_sleep_log), open)
                .addAction(0, c.getString(R.string.notif_not_now), HealthReminderReceiver.dismiss(c, ID_SLEEP)));
        prefs.edit().putString(HealthReminders.KEY_SLEEP_LAST, today.toString()).apply();
    }

    private static NotificationCompat.Builder base(Context c, int hue, PendingIntent open) {
        return NotificationHelper.privateLumen(c, NotificationChannels.HEALTH.id, hue)
                .setAutoCancel(true)
                .setContentIntent(open);
    }

    static Intent intent(Context c, String action) {
        return new Intent(c, HealthReminderReceiver.class).setAction(action);
    }
}
