package com.vitalflow.app.utils;

import android.app.NotificationChannel;
import android.app.NotificationManager;

import java.util.List;

/**
 * The app's notification categories (channels).
 *
 * <p>Android fixes a category's sound and vibration once it exists on a phone; only the user can change
 * them afterwards. To change those defaults, give the category a new id and add the old id to
 * {@link #RETIRED_IDS}, so it is removed from phones that already have it.
 */
public final class NotificationChannels {

    /** Two short buzzes. Vibration is played by Android and needs no permission from the app. */
    static final long[] REMINDER_VIBRATION = {0, 250, 150, 250};

    public static final class Spec {
        public final String id;
        final String name;
        final String description;
        final int importance;
        public final boolean vibrates;

        Spec(String id, String name, String description, int importance, boolean vibrates) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.importance = importance;
            this.vibrates = vibrates;
        }

        NotificationChannel toChannel() {
            NotificationChannel channel = new NotificationChannel(id, name, importance);
            channel.setDescription(description);
            if (vibrates) {
                channel.enableVibration(true);
                channel.setVibrationPattern(REMINDER_VIBRATION);
            }
            return channel;
        }
    }

    public static final Spec MEDS = new Spec("med_reminders_v2", "Medication Alerts",
            "Reminders to take medications and refill stock", NotificationManager.IMPORTANCE_HIGH, true);
    public static final Spec DOWNLOADS = new Spec("download_channel", "Downloads & Reports",
            "Progress status for PDF reports", NotificationManager.IMPORTANCE_LOW, false);
    public static final Spec WATER = new Spec("health_reminders_v2", "Daily Reminders",
            "Hydration and health reminders", NotificationManager.IMPORTANCE_DEFAULT, true);

    public static final Spec BACKUP = new Spec("backup_status", "Backup",
            "Scheduled backups that are waiting for internet or did not finish",
            NotificationManager.IMPORTANCE_DEFAULT, false);

    public static final Spec REPORTS = new Spec("report_reminders", "Report reminders",
            "Weekly and monthly reminders to look at your health report", NotificationManager.IMPORTANCE_DEFAULT, false);

    public static final Spec HEALTH = new Spec("health_nudges", "Health reminders",
            "Period coming, doses left today and reading check-ins", NotificationManager.IMPORTANCE_DEFAULT, true);

    /** The Medical ID on the lock screen, when the person turns it on: always there, silent. */
    public static final Spec MEDICAL_ID = new Spec("medical_id", "Medical ID",
            "Your Medical ID on the lock screen, when turned on in Settings", NotificationManager.IMPORTANCE_LOW, false);

    /** The workout in progress and the rest countdown while you're away from the app: silent. */
    public static final Spec WORKOUT = new Spec("workout_status", "Workout in progress",
            "The workout in progress and the rest timer", NotificationManager.IMPORTANCE_LOW, false);

    /** "Rest over": buzzes, so you know to start the next set. */
    public static final Spec REST_OVER = new Spec("workout_rest_over", "Rest timer",
            "When the rest between sets is over", NotificationManager.IMPORTANCE_HIGH, true);

    public static final Spec WORKOUT_REMINDERS = new Spec("workout_reminders", "Workout reminders",
            "A reminder on the days you choose to train", NotificationManager.IMPORTANCE_DEFAULT, true);

    public static final List<Spec> ALL = List.of(MEDS, DOWNLOADS, WATER, BACKUP, REPORTS, HEALTH, MEDICAL_ID,
            WORKOUT, REST_OVER, WORKOUT_REMINDERS);

    /** Earlier ids of MEDS and WATER, created without vibration. */
    public static final List<String> RETIRED_IDS = List.of("med_inventory_channel", "health_reminders");

    private NotificationChannels() {
    }

    /** Creates the current categories and removes the retired ones. Safe to call repeatedly. */
    public static void register(NotificationManager manager) {
        for (String id : RETIRED_IDS) {
            manager.deleteNotificationChannel(id);
        }
        for (Spec spec : ALL) {
            manager.createNotificationChannel(spec.toChannel());
        }
    }
}
