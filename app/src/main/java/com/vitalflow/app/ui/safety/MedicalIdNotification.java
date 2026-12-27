package com.vitalflow.app.ui.safety;

import com.vitalflow.app.data.people.Person;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.annotation.WorkerThread;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.vitalflow.app.R;
import com.vitalflow.app.ai.safety.AiRemoteConfig;
import com.vitalflow.app.ai.safety.EmergencyContacts;
import com.vitalflow.app.data.account.MedicalId;
import com.vitalflow.app.ui.profile.EmergencyContactSheet;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.utils.NotificationChannels;
import com.vitalflow.app.utils.NotificationHelper;
import com.vitalflow.app.widget.WidgetEntryPoint;

import dagger.hilt.android.EntryPointAccessors;
import io.reactivex.rxjava3.schedulers.Schedulers;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The Medical ID on the lock screen (docs/design/lumen-v5-family-emergency-fitness.html): a silent,
 * always-there notification, only when the person turns it on. It is the one notification shown in
 * full on the lock screen, on purpose: someone helping can read it and call a contact. Android lets
 * no app add to the phone's own emergency screen, so this is the nearest thing.
 */
public final class MedicalIdNotification {

    private static final String TAG = "MedicalId";
    static final int ID = 7300;

    private MedicalIdNotification() {
    }

    /** Shows, updates or removes the card to match the Medical ID and the setting. Any thread. */
    public static void refresh(Context context) {
        Context app = context.getApplicationContext();
        Schedulers.io().scheduleDirect(() -> {
            try {
                refreshNow(app);
            } catch (RuntimeException e) {
                AppLog.error(TAG, "Lock-screen Medical ID not updated", e);
            }
        });
    }

    @WorkerThread
    public static void refreshNow(Context context) {
        MedicalId id = MedicalId.load(context);
        if (!MedicalId.onLockScreen(context) || id.isEmpty()) {
            NotificationManagerCompat.from(context).cancel(ID);
            return;
        }
        List<String> medicines = MedicalIdText.currentMedicines(
                EntryPointAccessors.fromApplication(context, WidgetEntryPoint.class).getAppDao()
                        .getMedicationsSync(Person.YOU).blockingGet(), LocalDate.now());
        NotificationHelper.post(context, ID, build(context, id, medicines));
    }

    private static NotificationCompat.Builder build(Context c, MedicalId id, List<String> medicines) {
        String name = name(c);
        List<String> lines = new ArrayList<>();
        if (!id.bloodType().isEmpty()) lines.add(c.getString(R.string.notif_medical_id_blood, id.bloodType()));
        if (!id.allergies().isEmpty()) lines.add(c.getString(R.string.notif_medical_id_allergies, id.allergies()));
        if (!id.conditions().isEmpty()) lines.add(c.getString(R.string.notif_medical_id_conditions, id.conditions()));
        if (!medicines.isEmpty()) lines.add(c.getString(R.string.notif_medical_id_medicines, String.join(", ", medicines)));
        for (MedicalId.Contact contact : id.contacts()) {
            lines.add(c.getString(R.string.notif_medical_id_contact, contact.name(),
                    c.getString(EmergencyContactSheet.relationLabel(contact.relation())), contact.phone()));
        }
        String summary = lines.isEmpty() ? "" : lines.get(0);

        NotificationCompat.Builder b = NotificationHelper.lumen(c, NotificationChannels.MEDICAL_ID.id, R.color.lumen_hue_rose)
                .setContentTitle(name.isEmpty() ? c.getString(R.string.notif_medical_id_title_no_name)
                        : c.getString(R.string.notif_medical_id_title, name))
                .setContentText(summary)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(String.join("\n", lines)))
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setOngoing(true)
                .setSilent(true)
                .setShowWhen(false)
                .setContentIntent(NotificationHelper.getDeepLinkIntent(c, NotificationHelper.DEST_MEDICAL_ID, ID));

        // Call buttons open the dialler with the number in; the person presses call.
        int request = ID + 1;
        for (MedicalId.Contact contact : id.contacts().subList(0, Math.min(2, id.contacts().size()))) {
            b.addAction(R.drawable.ic_tb_phone, c.getString(R.string.medical_id_call, contact.name()),
                    dial(c, contact.phone(), request++));
        }
        String emergency = EmergencyContacts.current(c, new AiRemoteConfig().emergencyContactsJson()).emergencyNumber;
        if (emergency != null) {
            b.addAction(R.drawable.ic_tb_phone, c.getString(R.string.medical_id_call, emergency), dial(c, emergency, request));
        }
        return b;
    }

    private static PendingIntent dial(Context c, String number, int request) {
        Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse(EmergencyContacts.dialUri(number)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, request, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** The account's name, else the one given during onboarding. */
    private static String name(Context c) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        String name = user != null ? user.getDisplayName() : null;
        if (name == null || name.isBlank()) {
            name = c.getSharedPreferences("vital_prefs", Context.MODE_PRIVATE).getString("onboard_name", "");
        }
        return name == null ? "" : name.trim();
    }
}
