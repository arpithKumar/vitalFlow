package com.vitalflow.app.utils;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.annotation.ColorRes;
import androidx.core.app.NotificationManagerCompat;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.vitalflow.app.MainActivity;
import com.vitalflow.app.R;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.receivers.MedicationActionReceiver;
import com.vitalflow.app.workers.SnoozeWorker;

import java.util.concurrent.TimeUnit;

public class NotificationHelper {

    private static final String TAG = "Notifications";

    private static final String CHANNEL_ID_MEDS = NotificationChannels.MEDS.id;
    private static final String CHANNEL_ID_DOWNLOADS = NotificationChannels.DOWNLOADS.id;
    public static final String CHANNEL_ID_WATER = NotificationChannels.WATER.id;
    private static final int DOWNLOAD_NOTIF_ID = 999; // Unique ID for updating


    public static void scheduleDailyReminder(Context context, int intervalHours) {
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(ReminderWorker.class,
                intervalHours,
                TimeUnit.MINUTES)
                .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "daily_health_reminder",
                ExistingPeriodicWorkPolicy.UPDATE,
                request);
    }

    public static void cancelReminders(Context context) {
        WorkManager.getInstance(context).cancelUniqueWork("daily_health_reminder");
    }

    public static void createNotificationChannel(Context context) {
        NotificationManager notificationManager = context.getSystemService(NotificationManager.class);
        if (notificationManager == null) return;
        NotificationChannels.register(notificationManager);
    }

    public static final String EXTRA_NAVIGATE_TO = "navigate_to";
    public static final String DEST_HOME    = "home";
    public static final String DEST_MEDS    = "meds";
    public static final String DEST_VITALS  = "vitals";
    public static final String DEST_PERIOD  = "period";
    /** The Report screen (over Home). */
    public static final String DEST_REPORT  = "report";
    /** The Sleep page with the Log sleep sheet open (the morning sleep reminder). */
    public static final String DEST_SLEEP   = "sleep";
    /** The Medical ID page (its lock-screen card). */
    public static final String DEST_MEDICAL_ID = "medical_id";
    /** Settings › Focus areas (a widget or link for an area that's turned off). */
    public static final String DEST_FOCUS = "focus";
    /** The Fitness tab (Focus areas when Fitness is off). */
    public static final String DEST_FITNESS = "fitness";
    /** The workout still going (the ongoing workout notification). */
    public static final String DEST_WORKOUT = "workout";

    private static PendingIntent getOpenAppIntent(Context context) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        return PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Build a deep-link PendingIntent that navigates to a specific tab on arrival. */
    public static PendingIntent getDeepLinkIntent(Context context, String dest, int requestCode) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.putExtra(EXTRA_NAVIGATE_TO, dest);
        return PendingIntent.getActivity(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Every notification looks the same way: the VitalFlow mark, tinted with the hue of what it's about. */
    public static NotificationCompat.Builder lumen(Context context, String channel, @ColorRes int hue) {
        return new NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_stat_vitalflow)
                .setColor(ContextCompat.getColor(context, hue));
    }

    /**
     * As {@link #lumen}, for health details (medicine names, cycle dates, readings): the lock screen
     * shows only "Reminder · Unlock to see it"; the rest appears after unlocking.
     */
    public static NotificationCompat.Builder privateLumen(Context context, String channel, @ColorRes int hue) {
        NotificationCompat.Builder hidden = lumen(context, channel, hue)
                .setContentTitle(context.getString(R.string.notif_private_title))
                .setContentText(context.getString(R.string.notif_private_body));
        return lumen(context, channel, hue)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(hidden.build());
    }

    public static void post(Context context, int id, NotificationCompat.Builder builder) {
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build());
        } catch (SecurityException e) {
            AppLog.warn(TAG, "Notifications are off", e);
        }
    }

    // --- Report (PDF) ---

    public static void showDownloadProgress(Context context) {
        post(context, DOWNLOAD_NOTIF_ID, lumen(context, CHANNEL_ID_DOWNLOADS, R.color.lumen_action)
                .setContentTitle(context.getString(R.string.notif_report_making_title))
                .setContentText(context.getString(R.string.notif_report_making_body))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .setProgress(0, 0, true));
    }

    /** A file saved to Downloads; tapping opens it. Replaces the "making" notification. */
    public static void showFileSaved(Context context, Uri fileUri, String mime, @StringRes int title,
                                     @DrawableRes int icon) {
        if (fileUri == null) return;
        Intent open = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(fileUri, mime)
                .setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending = PendingIntent.getActivity(context, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        // Same id: replaces the "making" notification.
        post(context, DOWNLOAD_NOTIF_ID, lumen(context, CHANNEL_ID_DOWNLOADS, R.color.lumen_action)
                .setContentTitle(context.getString(title))
                .setContentText(context.getString(R.string.notif_report_ready_body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOngoing(false)
                .setProgress(0, 0, false)
                .setAutoCancel(true)
                .setContentIntent(pending)
                .addAction(icon, context.getString(R.string.notif_report_open), pending));
    }

    // --- Medicines ---

    /** "Mum · Levothyroxine" for someone you look after; the medicine's name alone for you. */
    public static String forPerson(Context context, @androidx.annotation.Nullable String personName, String medName) {
        if (personName == null || personName.trim().isEmpty()) return medName;
        String first = personName.trim().split("\\s+")[0];
        return context.getString(R.string.notif_for_person, first, medName);
    }

    public static void sendLowStockAlert(Context context, String medName, int count) {
        String body = context.getResources().getQuantityString(R.plurals.notif_refill_body, count, count);
        post(context, medName.hashCode(), privateLumen(context, CHANNEL_ID_MEDS, R.color.lumen_hue_violet)
                .setContentTitle(context.getString(R.string.notif_refill_title, medName))
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(getDeepLinkIntent(context, DEST_MEDS, 20)));
    }

    public static void sendMedicationReminder(Context context, Medication med) {
        sendMedicationReminder(context, med, med.getTime(), null);
    }

    /**
     * A dose is due: its name, dose and time, with Taken and Snooze (1 hour). Someone else's dose is
     * titled "Mum · Levothyroxine"; on the lock screen every dose only says "Reminder".
     */
    public static void sendMedicationReminder(Context context, Medication med, String displayTime,
                                              @androidx.annotation.Nullable String personName) {
        int uniqueId = (med.getId() + displayTime).hashCode();

        Intent takenIntent = new Intent(context, MedicationActionReceiver.class)
                .setAction("ACTION_MARK_TAKEN")
                .putExtra("med_id", med.getId())
                .putExtra("notif_id", uniqueId);
        PendingIntent takenPending = PendingIntent.getBroadcast(
                context, uniqueId + 1, takenIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent snoozeIntent = new Intent(context, MedicationActionReceiver.class)
                .setAction("ACTION_SNOOZE")
                .putExtra("med_id", med.getId())
                .putExtra("med_name", med.getName())
                .putExtra("person_name", personName)
                .putExtra("notif_id", uniqueId);
        PendingIntent snoozePending = PendingIntent.getBroadcast(
                context, uniqueId + 2, snoozeIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String dosage = med.getDosage() != null ? med.getDosage().trim() : "";
        String time = displayTime != null ? displayTime : "";
        String body = dosage.isEmpty() ? context.getString(R.string.notif_dose_body_time, time)
                : context.getString(R.string.notif_dose_body, dosage, time);
        post(context, uniqueId, privateLumen(context, CHANNEL_ID_MEDS, R.color.lumen_hue_violet)
                .setContentTitle(personName != null ? forPerson(context, personName, med.getName())
                        : context.getString(R.string.notif_dose_title, med.getName()))
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(getDeepLinkIntent(context, DEST_MEDS, uniqueId))
                .addAction(R.drawable.ic_tb_check, context.getString(R.string.notif_dose_taken), takenPending)
                .addAction(R.drawable.ic_tb_clock, context.getString(R.string.notif_dose_snooze), snoozePending));
    }

    /** Snoozes a reminder for an hour and says when it comes back. */
    public static void scheduleSnooze(Context context, String medId, String medName,
                                      @androidx.annotation.Nullable String personName) {
        androidx.work.Data inputData = new androidx.work.Data.Builder()
                .putString("med_id", medId)
                .putString("med_name", medName)
                .putString("person_name", personName)
                .build();
        OneTimeWorkRequest snoozeRequest = new OneTimeWorkRequest.Builder(SnoozeWorker.class)
                .setInitialDelay(1, TimeUnit.HOURS)
                .setInputData(inputData)
                .build();
        androidx.work.WorkManager.getInstance(context).enqueue(snoozeRequest);
        sendSnoozeConfirmation(context, medName);
    }

    private static void sendSnoozeConfirmation(Context context, String medName) {
        String at = java.time.LocalTime.now().plusHours(1)
                .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT));
        String name = medName != null ? medName : context.getString(R.string.notif_snooze_any);
        post(context, 9001, privateLumen(context, CHANNEL_ID_MEDS, R.color.lumen_hue_violet)
                .setContentTitle(context.getString(R.string.notif_snooze_title))
                .setContentText(context.getString(R.string.notif_snooze_body, name, at))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setAutoCancel(true)
                .setContentIntent(getDeepLinkIntent(context, DEST_MEDS, 9001))
                .setTimeoutAfter(TimeUnit.HOURS.toMillis(1))); // gone when the real reminder comes
    }

    // --- Streak ---

    /** Once at 7, 30 and 100 days in a row. */
    public static void sendStreakMilestoneNotification(Context context, int streakDays) {
        int title, body;
        if (streakDays == 7) {
            title = R.string.notif_streak_7_title;
            body = R.string.notif_streak_7_body;
        } else if (streakDays == 30) {
            title = R.string.notif_streak_30_title;
            body = R.string.notif_streak_30_body;
        } else if (streakDays == 100) {
            title = R.string.notif_streak_100_title;
            body = R.string.notif_streak_100_body;
        } else {
            return;
        }
        String text = context.getString(body);
        post(context, ("streak_" + streakDays).hashCode(), lumen(context, CHANNEL_ID_WATER, R.color.lumen_hue_amber)
                .setContentTitle(context.getString(title))
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(getDeepLinkIntent(context, DEST_HOME, 300 + streakDays)));
    }
}