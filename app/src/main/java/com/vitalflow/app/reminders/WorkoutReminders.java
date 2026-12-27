package com.vitalflow.app.reminders;

import android.content.Context;

import com.vitalflow.app.R;
import com.vitalflow.app.data.account.FocusAreas;
import com.vitalflow.app.data.account.FocusChoice;
import com.vitalflow.app.data.fitness.FitnessDao;
import com.vitalflow.app.data.fitness.FitnessSettings;
import com.vitalflow.app.data.fitness.Rotation;
import com.vitalflow.app.data.fitness.Routine;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.data.fitness.WorkoutReminderRule;
import com.vitalflow.app.data.people.Person;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.NotificationChannels;
import com.vitalflow.app.utils.NotificationHelper;
import com.vitalflow.app.widget.WidgetEntryPoint;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import dagger.hilt.android.EntryPointAccessors;

/**
 * The optional workout reminder (Fitness settings; off by default): an alarm at the chosen time each
 * day ({@link ReminderAlarms}) that reminds you on the chosen days, unless you already trained that
 * day. Yours only.
 */
public final class WorkoutReminders {

    static final int NOTIF_ID = 4601;

    private WorkoutReminders() {
    }

    /** After a settings change (switch, days or time): the alarm is set again, or cancelled. */
    public static void changed(Context c) {
        ReminderAlarms.changed(c, ReminderAlarms.Kind.WORKOUT);
    }

    /** The daily check, when its alarm rings (on a background thread). */
    static void check(Context c) {
        try {
            FitnessSettings s = FitnessSettings.of(c);
            FocusChoice focus = FocusAreas.read(c);
            if (!s.reminderOn() || !focus.has(FocusChoice.FITNESS)) return;
            FitnessDao dao = EntryPointAccessors.fromApplication(c, WidgetEntryPoint.class).getFitnessDao();
            List<Workout> mine = dao.getWorkoutsSync(Person.YOU).blockingGet();
            if (!WorkoutReminderRule.due(s.reminderDays(), LocalDate.now(), mine, ZoneId.systemDefault())) {
                return;
            }
            List<Routine> routines = dao.getRoutinesSync(Person.YOU).blockingGet();
            Routine next = Rotation.next(routines, mine);
            String text = next != null ? c.getString(R.string.notif_workout_reminder_next, next.name)
                    : c.getString(R.string.notif_workout_reminder_plain);
            NotificationHelper.post(c, NOTIF_ID, NotificationHelper.privateLumen(c, NotificationChannels.WORKOUT_REMINDERS.id,
                            R.color.lumen_hue_green)
                    .setContentTitle(c.getString(R.string.notif_workout_reminder_title))
                    .setContentText(text)
                    .setAutoCancel(true)
                    .setContentIntent(NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_FITNESS, NOTIF_ID)));
        } catch (RuntimeException e) {
            AppLog.error("WorkoutReminders", "Workout reminder not checked", e);
        }
    }
}
