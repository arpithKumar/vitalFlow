package com.vitalflow.app.data.repository;

import com.vitalflow.app.data.people.Person;
import com.vitalflow.app.data.people.PersonKeys;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.WorkerThread;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;
import com.vitalflow.app.utils.AppLog;
import com.vitalflow.app.ai.safety.AiFeedback;
import com.vitalflow.app.data.account.ProfilePhoto;
import com.vitalflow.app.data.account.RestoredSettings;
import com.vitalflow.app.data.account.SettingsBackup;
import com.vitalflow.app.data.dao.AppDao;
import com.vitalflow.app.data.fitness.CustomExercise;
import com.vitalflow.app.data.fitness.FitnessDao;
import com.vitalflow.app.data.fitness.Routine;
import com.vitalflow.app.data.fitness.Workout;
import com.vitalflow.app.data.fitness.WorkoutSet;
import com.vitalflow.app.data.entity.DailyHealth;
import com.vitalflow.app.data.entity.FoodLog;
import com.vitalflow.app.data.entity.Medication;
import com.vitalflow.app.data.entity.MedicationHistory;
import com.vitalflow.app.data.entity.PeriodLog;
import com.vitalflow.app.data.entity.SyncDeletion;
import com.vitalflow.app.data.entity.Vital;
import com.vitalflow.app.data.repair.StoredDateRepairJob;
import com.vitalflow.app.data.sync.SyncMerge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

/**
 * Two-way sync of the five record types with the signed-in account's Firestore backup
 * ({@code users/{uid}/<collection>/<id>}).
 *
 * <p>Each sync downloads only documents written since the last one (by their server-side
 * {@code syncedAt}), applies them where they are newer than this phone's copy ({@link SyncMerge}),
 * then uploads the records changed on this phone ({@code pendingSync}) and its pending deletions.
 * What to upload is never decided by comparing times, so phones whose clocks differ cannot cause a
 * downloaded record to be sent back, or a deletion to be undone. A deletion
 * is uploaded as a marker ({@code deleted: true}) so the user's other phones delete the record too.
 * The first sync on a phone, or after signing in, exchanges everything.
 */
@Singleton
public class SyncRepository {

    private static final String TAG = "SyncRepo";
    private static final String SYNCED_AT = "syncedAt";
    private static final String DELETED = "deleted";
    private static final String UPDATED_AT = "updatedAt";
    private static final long TIMEOUT_S = 30;
    /** Each record is two writes (the record, then its server time); Firestore allows 500 per batch. */
    private static final int RECORDS_PER_BATCH = 200;

    /** Account settings (erased on log out, so signing in again starts with a full exchange). */
    private static final String PREFS = "vital_prefs";
    private static final String KEY_PULLED_PREFIX = "sync_pulled_";
    /** Fingerprint of the settings last uploaded, so unchanged settings are not sent again. */
    private static final String KEY_SETTINGS_UPLOADED = "sync_settings_uploaded";
    /** The backed-up settings were brought to this phone (an account setting: erased on log out). */
    private static final String KEY_SETTINGS_RESTORED = "sync_settings_restored";

    private final Context context;
    private final AppDao appDao;
    private final FirebaseFirestore firestore;
    private final FirebaseAuth auth;
    private final StoredDateRepairJob dateRepair;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<Synced<?>> collections = new ArrayList<>();

    public interface OnSyncListener {
        void onProgress(int current, int total);

        void onComplete(boolean success, String message);
    }

    @Inject
    public SyncRepository(@ApplicationContext Context context, AppDao appDao, FitnessDao fitnessDao,
                          StoredDateRepairJob dateRepair) {
        this.context = context;
        this.appDao = appDao;
        this.dateRepair = dateRepair;
        this.firestore = FirebaseFirestore.getInstance();
        this.auth = FirebaseAuth.getInstance();

        collections.add(new Synced<>(SyncDeletion.MEDICATIONS, Medication.class, Medication::getId,
                Medication::getUpdatedAt, () -> appDao.getAllMedicationsSync().blockingGet(),
                appDao::putMedication, appDao::removeMedication, Medication::isPendingSync, appDao::markMedicationUploaded));
        collections.add(new Synced<>(SyncDeletion.VITALS, Vital.class, Vital::getId,
                Vital::getUpdatedAt, () -> appDao.getAllVitalsSync().blockingGet(),
                appDao::putVital, appDao::removeVital, Vital::isPendingSync, appDao::markVitalUploaded));
        // Day records: your own keep the date as their id (older backups still restore), someone else's
        // are "person~date" (PersonKeys).
        collections.add(new Synced<>(SyncDeletion.DAILY_HEALTH, DailyHealth.class,
                d -> PersonKeys.docId(d.getPersonId(), d.getDate()),
                DailyHealth::getUpdatedAt, () -> appDao.getAllDailyHealthSync().blockingGet(),
                appDao::putDailyHealth,
                id -> appDao.removeDailyHealth(PersonKeys.personOf(id), PersonKeys.dateOf(id)),
                DailyHealth::isPendingSync,
                (id, at) -> appDao.markDailyHealthUploaded(PersonKeys.personOf(id), PersonKeys.dateOf(id), at)));
        collections.add(new Synced<>(SyncDeletion.PERIOD_LOGS, PeriodLog.class, log -> PersonKeys.docId(log.personId, log.date),
                log -> log.updatedAt, () -> appDao.getEveryPeriodLogSync().blockingGet(),
                appDao::putPeriodLog,
                id -> appDao.removePeriodLog(PersonKeys.personOf(id), PersonKeys.dateOf(id)),
                log -> log.pendingSync,
                (id, at) -> appDao.markPeriodLogUploaded(PersonKeys.personOf(id), PersonKeys.dateOf(id), at)));
        collections.add(new Synced<>(SyncDeletion.PEOPLE, Person.class, p -> p.id,
                p -> p.updatedAt, () -> appDao.getPeopleSync().blockingGet(),
                appDao::putPerson, appDao::removePerson, p -> p.pendingSync, appDao::markPersonUploaded));
        collections.add(new Synced<>(SyncDeletion.FOOD_LOGS, FoodLog.class, log -> log.id,
                log -> log.updatedAt, () -> appDao.getAllFoodLogsSync().blockingGet(),
                appDao::putFoodLog, appDao::removeFoodLog, log -> log.pendingSync, appDao::markFoodLogUploaded));
        // Each phone numbers its own rows, so a downloaded entry gets a new row number here.
        collections.add(new Synced<>(SyncDeletion.MEDICATION_HISTORY, MedicationHistory.class, h -> h.syncId,
                h -> h.updatedAt, () -> appDao.getEveryMedicationHistorySync().blockingGet(),
                h -> {
                    h.id = 0;
                    return appDao.putMedicationHistory(h);
                },
                appDao::removeMedicationHistory, h -> h.pendingSync, appDao::markMedicationHistoryUploaded));
        // Fitness: under your account like everything else, family members' included (personId).
        collections.add(new Synced<>(SyncDeletion.WORKOUTS, Workout.class, w -> w.id, w -> w.updatedAt,
                () -> fitnessDao.getEveryWorkoutSync().blockingGet(), fitnessDao::putWorkout, fitnessDao::removeWorkout,
                w -> w.pendingSync, fitnessDao::markWorkoutUploaded));
        collections.add(new Synced<>(SyncDeletion.WORKOUT_SETS, WorkoutSet.class, s -> s.id, s -> s.updatedAt,
                () -> fitnessDao.getEverySetSync().blockingGet(), fitnessDao::putSet, fitnessDao::removeSet,
                s -> s.pendingSync, fitnessDao::markSetUploaded));
        collections.add(new Synced<>(SyncDeletion.ROUTINES, Routine.class, r -> r.id, r -> r.updatedAt,
                () -> fitnessDao.getEveryRoutineSync().blockingGet(), fitnessDao::putRoutine, fitnessDao::removeRoutine,
                r -> r.pendingSync, fitnessDao::markRoutineUploaded));
        collections.add(new Synced<>(SyncDeletion.EXERCISES, CustomExercise.class, e -> e.id, e -> e.updatedAt,
                () -> fitnessDao.getExercisesSync().blockingGet(), fitnessDao::putExercise, fitnessDao::removeExercise,
                e -> e.pendingSync, fitnessDao::markExerciseUploaded));
    }

    // --- 1. BLOCKING SYNC (WorkManager, log out, sign-in restore) ---
    @WorkerThread
    public boolean syncDataBlocking() {
        if (auth.getCurrentUser() == null) return false;
        try {
            int skipped = performSync(null).skipped;
            // A retry cannot fix a record that does not map to the entity, so this is not a failure.
            if (skipped > 0) AppLog.warn(TAG, skipped + " cloud records could not be restored");
            markBackedUp();
            return true;
        } catch (Exception e) {
            AppLog.error(TAG, "Sync failed", e);
            return false;
        }
    }

    /** Settings key of the last time this phone's data reached the cloud (any kind of sync). */
    public static final String KEY_LAST_BACKUP = "last_sync_timestamp";

    private void markBackedUp() {
        context.getSharedPreferences("vital_prefs", Context.MODE_PRIVATE).edit()
                .putLong(KEY_LAST_BACKUP, System.currentTimeMillis()).apply();
    }

    // --- 2. ASYNC SYNC (Settings > Sync Now) ---
    @SuppressLint("CheckResult") // runs to completion; the singleton outlives every screen
    public void syncDataToCloud(OnSyncListener listener) {
        if (auth.getCurrentUser() == null) {
            notifyComplete(listener, false, "User not logged in");
            return;
        }
        Single.fromCallable(() -> performSync(listener).skipped)
                .subscribeOn(Schedulers.io())
                .subscribe(
                        skipped -> {
                            markBackedUp();
                            // The upload worked, but some cloud records could not be turned back into
                            // local ones. Say so instead of reporting a clean sync.
                            if (skipped > 0) {
                                notifyComplete(listener, false,
                                        skipped + " records could not be restored from the cloud");
                            } else {
                                notifyComplete(listener, true, "Sync Complete");
                            }
                        },
                        e -> {
                            AppLog.error(TAG, "Sync failed", e);
                            notifyComplete(listener, false, e.getMessage());
                        });
    }

    // --- 2b. RESTORE FROM CLOUD (Settings) ---

    /** How a restore from the cloud went. */
    public interface OnRestoreListener {
        void onProgress(int current, int total);

        /** {@code restored}: records brought back (new on this phone, or newer than its copy). */
        void onRestored(int restored);

        void onFailed();
    }

    /**
     * Brings back everything in the backup: downloads the whole backup again (not only what changed
     * since the last sync), and the backed-up settings unless this phone changed its own since they
     * were last backed up. The newer copy of each record wins, so nothing newer on this phone is lost.
     * Then backs up as usual. Listener calls arrive on the main thread.
     */
    @SuppressLint("CheckResult") // runs to completion; the singleton outlives every screen
    public void restoreFromCloud(OnRestoreListener listener) {
        Single.fromCallable(() -> {
                    SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                    SharedPreferences.Editor editor = prefs.edit();
                    for (Synced<?> c : collections) editor.remove(KEY_PULLED_PREFIX + c.name);
                    editor.remove(KEY_SETTINGS_RESTORED).apply();
                    return performSync(new OnSyncListener() {
                        @Override
                        public void onProgress(int current, int total) {
                            listener.onProgress(current, total);
                        }

                        @Override
                        public void onComplete(boolean success, String message) {
                        }
                    });
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(pulled -> {
                    markBackedUp();
                    if (pulled.skipped > 0) AppLog.warn(TAG, pulled.skipped + " cloud records could not be restored");
                    listener.onRestored(pulled.saved);
                }, e -> {
                    AppLog.error(TAG, "Restore from cloud failed", e);
                    listener.onFailed();
                });
    }

    /**
     * Downloads changes, applies them, uploads this phone's changes and deletions. Throws on any
     * network or write failure, so nothing is marked as uploaded that was not.
     *
     * @return how many cloud documents could not be turned back into local records (0 = a clean sync)
     */
    @WorkerThread
    private synchronized Pulled performSync(OnSyncListener listener) throws Exception {
        if (auth.getCurrentUser() == null) throw new IllegalStateException("Not signed in");
        String uid = auth.getCurrentUser().getUid();
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        Map<String, Long> pendingDeletions = new HashMap<>();
        for (SyncDeletion d : appDao.getAllDeletionsSync().blockingGet()) {
            pendingDeletions.put(key(d.collection, d.docId), d.deletedAt);
        }

        int steps = collections.size() + 2;
        int step = 0;
        Pulled pulled = new Pulled();
        for (Synced<?> c : collections) {
            notifyProgress(listener, ++step, steps);
            download(uid, c, prefs, pendingDeletions, pulled);
        }
        // The backup may hold dates written by an older version in the phone's language.
        dateRepair.run();

        notifyProgress(listener, ++step, steps);
        for (Synced<?> c : collections) {
            upload(uid, c, pulled.missingInCloud.getOrDefault(c.name, Collections.emptySet()));
        }
        uploadDeletions(uid);
        syncSettings(uid, prefs);
        syncProfilePhoto(uid);
        notifyProgress(listener, ++step, steps);
        return pulled;
    }

    /** What a sync brought down from the cloud. */
    private static final class Pulled {
        /** Records saved on the phone from the cloud (new, or newer than the phone's copy). */
        int saved;
        /** Cloud records that could not be turned back into local ones. */
        int skipped;
        /** Per collection: records on the phone that a full download found missing from the backup. */
        final Map<String, Set<String>> missingInCloud = new HashMap<>();
    }

    private <T> void download(String uid, Synced<T> c, SharedPreferences prefs, Map<String, Long> pendingDeletions,
                              Pulled pulled) throws Exception {
        CollectionReference ref = collection(uid, c.name);
        Timestamp since = readTimestamp(prefs.getString(KEY_PULLED_PREFIX + c.name, null));
        Query query = since == null ? ref : ref.whereGreaterThan(SYNCED_AT, since);
        List<DocumentSnapshot> docs = Tasks.await(query.get(Source.SERVER), TIMEOUT_S, TimeUnit.SECONDS).getDocuments();
        AppLog.debug(TAG, c.name + ": downloaded " + docs.size() + (since == null ? " (full)" : ""));

        Map<String, Long> phone = new HashMap<>();
        for (T item : c.all.get()) phone.put(c.id.apply(item), c.updatedAt.applyAsLong(item));

        if (since == null) {
            // The whole backup came down: anything this phone has that it lacks goes up again.
            Set<String> cloudIds = new HashSet<>();
            for (DocumentSnapshot doc : docs) cloudIds.add(doc.getId());
            Set<String> missing = SyncMerge.missingInCloud(phone.keySet(), cloudIds);
            if (!missing.isEmpty()) {
                AppLog.warn(TAG, c.name + ": " + missing.size() + " records missing from the backup, uploading again");
                pulled.missingInCloud.put(c.name, missing);
            }
        }

        Timestamp newest = since;
        for (DocumentSnapshot doc : docs) {
            Timestamp syncedAt = doc.getTimestamp(SYNCED_AT);
            if (syncedAt != null && (newest == null || syncedAt.compareTo(newest) > 0)) newest = syncedAt;

            Long cloudUpdatedAt = doc.getLong(UPDATED_AT);
            SyncMerge.Action action = SyncMerge.decide(phone.get(doc.getId()),
                    pendingDeletions.get(key(c.name, doc.getId())),
                    cloudUpdatedAt == null ? 0 : cloudUpdatedAt,
                    Boolean.TRUE.equals(doc.getBoolean(DELETED)));
            try {
                if (action == SyncMerge.Action.SAVE_CLOUD_COPY) {
                    T item = doc.toObject(c.type);
                    if (item == null) continue;
                    // pendingSync is never uploaded, so the cloud copy arrives with it off: not sent back.
                    c.put.apply(item).blockingAwait();
                    pulled.saved++;
                } else if (action == SyncMerge.Action.DELETE_ON_PHONE) {
                    c.remove.apply(doc.getId()).blockingAwait();
                }
            } catch (RuntimeException e) {
                pulled.skipped++;
                AppLog.error(TAG, "Could not restore a " + c.name + " record", e);
            }
        }
        if (newest != null) prefs.edit().putString(KEY_PULLED_PREFIX + c.name, writeTimestamp(newest)).apply();
    }

    /** Uploads this phone's changes, plus {@code alsoUpload}: records the backup turned out to lack. */
    private <T> void upload(String uid, Synced<T> c, Set<String> alsoUpload) throws Exception {
        CollectionReference ref = collection(uid, c.name);
        List<T> changed = new ArrayList<>();
        for (T item : c.all.get()) {
            String id = c.id.apply(item);
            if (id == null || id.trim().isEmpty()) continue;
            if (c.pending.test(item) || alsoUpload.contains(id)) changed.add(item);
        }
        AppLog.debug(TAG, c.name + ": uploading " + changed.size());
        for (int start = 0; start < changed.size(); start += RECORDS_PER_BATCH) {
            WriteBatch batch = firestore.batch();
            List<T> part = changed.subList(start, Math.min(start + RECORDS_PER_BATCH, changed.size()));
            for (T item : part) {
                var doc = ref.document(c.id.apply(item));
                // A full write, so a record restored after a deletion loses its deletion marker.
                batch.set(doc, item);
                batch.update(doc, SYNCED_AT, FieldValue.serverTimestamp(), DELETED, false);
            }
            Tasks.await(batch.commit(), TIMEOUT_S, TimeUnit.SECONDS);
            // Uploaded; a record changed again meanwhile keeps its flag and goes up next time.
            for (T item : part) c.markUploaded.apply(c.id.apply(item), c.updatedAt.applyAsLong(item)).blockingAwait();
        }
    }

    private void uploadDeletions(String uid) throws Exception {
        List<SyncDeletion> deletions = appDao.getAllDeletionsSync().blockingGet();
        AppLog.debug(TAG, "deletions: uploading " + deletions.size());
        for (int start = 0; start < deletions.size(); start += RECORDS_PER_BATCH) {
            List<SyncDeletion> part = deletions.subList(start, Math.min(start + RECORDS_PER_BATCH, deletions.size()));
            WriteBatch batch = firestore.batch();
            for (SyncDeletion d : part) {
                Map<String, Object> marker = new HashMap<>();
                marker.put(DELETED, true);
                marker.put(UPDATED_AT, d.deletedAt);
                marker.put(SYNCED_AT, FieldValue.serverTimestamp());
                batch.set(collection(uid, d.collection).document(d.docId), marker, SetOptions.merge());
            }
            Tasks.await(batch.commit(), TIMEOUT_S, TimeUnit.SECONDS);
            for (SyncDeletion d : part) appDao.clearDeletion(d.collection, d.docId).blockingAwait();
        }
    }

    /**
     * The person's settings ({@link SettingsBackup}). On the first backup after signing in on a phone
     * (new phone, reinstall, signing in again) the backed-up settings come down and replace this
     * phone's (unless this phone changed its own since they were last backed up); after that, this
     * phone's go up whenever they changed.
     */
    private void syncSettings(String uid, SharedPreferences prefs) throws Exception {
        DocumentReference doc = collection(uid, SettingsBackup.COLLECTION).document(SettingsBackup.DOCUMENT);
        String uploaded = prefs.getString(KEY_SETTINGS_UPLOADED, null);
        boolean phoneChanged = uploaded != null
                && !uploaded.equals(String.valueOf(SettingsBackup.read(context).hashCode()));
        if (!prefs.getBoolean(KEY_SETTINGS_RESTORED, false) && !phoneChanged) {
            DocumentSnapshot saved = Tasks.await(doc.get(Source.SERVER), TIMEOUT_S, TimeUnit.SECONDS);
            if (saved.exists()) {
                SettingsBackup.apply(context, saved.getData());
                mainHandler.post(() -> RestoredSettings.takeEffect(context));
                AppLog.debug(TAG, "settings: restored");
            }
            prefs.edit().putBoolean(KEY_SETTINGS_RESTORED, true).apply();
        }
        Map<String, Object> current = SettingsBackup.read(context);
        String fingerprint = String.valueOf(current.hashCode());
        if (fingerprint.equals(prefs.getString(KEY_SETTINGS_UPLOADED, null))) return;
        Tasks.await(doc.set(current), TIMEOUT_S, TimeUnit.SECONDS);
        prefs.edit().putString(KEY_SETTINGS_UPLOADED, fingerprint).apply();
        AppLog.debug(TAG, "settings: uploaded");
    }

    // --- 3. ACCOUNT DELETION ---
    /**
     * Deletes the signed-in account's whole backup, reading from the server (not the local cache) so
     * nothing is missed. Throws if any part fails, so the account is not deleted with data left behind.
     */
    @WorkerThread
    public void deleteAllCloudDataBlocking() throws Exception {
        if (auth.getCurrentUser() == null) throw new IllegalStateException("Not signed in");
        String uid = auth.getCurrentUser().getUid();
        List<String> names = new ArrayList<>();
        for (Synced<?> c : collections) names.add(c.name);
        names.add(AiFeedback.COLLECTION); // AI feedback the person sent (docs/AI_SAFETY.md §6)
        names.add(ProfilePhoto.CLOUD_COLLECTION); // the small copy of the profile photo
        names.add(SettingsBackup.COLLECTION);      // goals, reminders and other settings
        for (String name : names) {
            List<DocumentSnapshot> docs = Tasks.await(collection(uid, name).get(Source.SERVER), TIMEOUT_S,
                    TimeUnit.SECONDS).getDocuments();
            for (int start = 0; start < docs.size(); start += 400) {
                WriteBatch batch = firestore.batch();
                for (DocumentSnapshot doc : docs.subList(start, Math.min(start + 400, docs.size()))) {
                    batch.delete(doc.getReference());
                }
                Tasks.await(batch.commit(), TIMEOUT_S, TimeUnit.SECONDS);
            }
        }
        Tasks.await(firestore.collection("users").document(uid).delete(), TIMEOUT_S, TimeUnit.SECONDS);
    }

    // --- HELPERS ---
    /**
     * The profile photo's one cloud document (its choice and, for an own photo, a small JPEG): this
     * phone's change goes up; a newer one from elsewhere comes down.
     */
    private void syncProfilePhoto(String uid) throws Exception {
        DocumentReference doc = collection(uid, ProfilePhoto.CLOUD_COLLECTION).document("photo");
        DocumentSnapshot remote = Tasks.await(doc.get(Source.SERVER), TIMEOUT_S, TimeUnit.SECONDS);
        Long remoteUpdated = remote.exists() ? remote.getLong(UPDATED_AT) : null;
        long localUpdated = ProfilePhoto.updated(context);
        if (ProfilePhoto.pending(context) && (remoteUpdated == null || localUpdated >= remoteUpdated)) {
            Map<String, Object> data = new HashMap<>();
            data.put("mode", ProfilePhoto.storedMode(context));
            data.put("image", ProfilePhoto.backupImage(context));
            data.put(UPDATED_AT, localUpdated);
            Tasks.await(doc.set(data), TIMEOUT_S, TimeUnit.SECONDS);
            ProfilePhoto.uploaded(context, localUpdated);
        } else if (remoteUpdated != null && remoteUpdated > localUpdated) {
            ProfilePhoto.restoreFromBackup(context, remote.getString("mode"), remote.getString("image"), remoteUpdated);
        }
    }

    private CollectionReference collection(String uid, String name) {
        return firestore.collection("users").document(uid).collection(name);
    }

    private static String key(String collection, String docId) {
        return collection + "|" + docId;
    }

    /** Server times keep their nanoseconds ("seconds:nanos"), so no document is skipped or re-read. */
    private static String writeTimestamp(Timestamp t) {
        return t.getSeconds() + ":" + t.getNanoseconds();
    }

    private static Timestamp readTimestamp(String stored) {
        if (stored == null) return null;
        String[] parts = stored.split(":");
        try {
            return new Timestamp(Long.parseLong(parts[0]), parts.length > 1 ? Integer.parseInt(parts[1]) : 0);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void notifyProgress(OnSyncListener listener, int current, int total) {
        if (listener != null) mainHandler.post(() -> listener.onProgress(current, total));
    }

    private void notifyComplete(OnSyncListener listener, boolean success, String message) {
        if (listener != null) mainHandler.post(() -> listener.onComplete(success, message));
    }

    /** One synced record type: its collection, how to read its id and change time, and how to write it. */
    private static final class Synced<T> {
        final String name;
        final Class<T> type;
        final Function<T, String> id;
        final ToLongFunction<T> updatedAt;
        final Supplier<List<T>> all;
        final Function<T, Completable> put;
        final Function<String, Completable> remove;
        final Predicate<T> pending;
        final BiFunction<String, Long, Completable> markUploaded;

        Synced(String name, Class<T> type, Function<T, String> id, ToLongFunction<T> updatedAt,
               Supplier<List<T>> all, Function<T, Completable> put, Function<String, Completable> remove,
               Predicate<T> pending, BiFunction<String, Long, Completable> markUploaded) {
            this.name = name;
            this.type = type;
            this.id = id;
            this.updatedAt = updatedAt;
            this.all = all;
            this.put = put;
            this.remove = remove;
            this.pending = pending;
            this.markUploaded = markUploaded;
        }
    }
}
