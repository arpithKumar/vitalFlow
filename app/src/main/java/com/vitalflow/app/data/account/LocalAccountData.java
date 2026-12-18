package com.vitalflow.app.data.account;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.core.app.NotificationManagerCompat;

import com.vitalflow.app.data.AppDatabase;
import com.vitalflow.app.utils.SecurePrefsHelper;
import com.vitalflow.app.utils.WidgetUpdateHelper;

import java.util.Set;
import java.io.File;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

/**
 * The signed-in account's data on this phone: the database, account settings, the Gemini key, scan
 * photos and exports. Erased on log out and before a different account syncs (see
 * {@link LocalDataOwner}). The cloud backup is not touched: signing in again restores it.
 *
 * <p>Phone settings stay: theme, permissions, onboarding done, the crash-report choice.
 */
@Singleton
public class LocalAccountData {

    private static final String OWNER_FILE = "account_prefs";
    private static final String OWNER_KEY = "local_data_owner_uid";

    private final Context context;
    private final AppDatabase database;

    @Inject
    public LocalAccountData(@ApplicationContext Context context, AppDatabase database) {
        this.context = context;
        this.database = database;
    }

    /** Before a sign-in syncs: erase another account's data, then record this one as the owner. */
    @WorkerThread
    public void prepareForSignIn(String uid) {
        String owner = owner();
        // With no owner yet (a new install, or after a log out) the name and goals from onboarding
        // were chosen by this person just now: keep them.
        if (LocalDataOwner.onSignIn(owner, uid) == LocalDataOwner.Action.WIPE) wipe(owner == null);
        setOwner(uid);
    }

    /**
     * True when the phone holds another account's data (kept after it logged out). Signing in must
     * then erase it first, so ask the person before going on. Only reads a saved setting, so it is
     * fine on the main thread.
     */
    public boolean holdsAnotherAccount(String uid) {
        String owner = owner();
        return owner != null && !owner.equals(uid);
    }

    /** On app start: someone signed in before owners were recorded keeps their data. */
    public void adoptOnAppStart(@Nullable String uid) {
        if (LocalDataOwner.onAppStart(owner(), uid) == LocalDataOwner.Action.ADOPT) setOwner(uid);
    }

    /**
     * Erases the account's data from this phone. Never touches the cloud backup. Writes with commit():
     * the result must be on disk before the sign-out or sync that follows, and this runs off the main
     * thread.
     */
    @SuppressLint("ApplySharedPref")
    @WorkerThread
    public void wipe() {
        wipe(false);
    }

    @SuppressLint("ApplySharedPref") // see wipe()
    @WorkerThread
    private void wipe(boolean keepOnboarding) {
        database.clearAllTables();

        SharedPreferences prefs = context.getSharedPreferences(AccountPrefs.FILE, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        Set<String> stored = prefs.getAll().keySet();
        for (String key : keepOnboarding ? AccountPrefs.keysToRemoveBeforeFirstSignIn(stored)
                : AccountPrefs.keysToRemove(stored)) {
            editor.remove(key);
        }
        editor.commit();

        SecurePrefsHelper.clearAll(context);

        ProfilePhoto.deleteFile(context);
        File[] files = context.getFilesDir().listFiles((dir, name) -> name.startsWith("rx_"));
        if (files != null) for (File f : files) deleteQuietly(f);
        deleteTree(new File(context.getCacheDir(), "scans"));
        deleteTree(new File(context.getCacheDir(), "exports"));

        NotificationManagerCompat.from(context).cancelAll();
        WidgetUpdateHelper.updateWidgets(context);
        setOwner(null);
    }

    @Nullable
    private String owner() {
        return context.getSharedPreferences(OWNER_FILE, Context.MODE_PRIVATE).getString(OWNER_KEY, null);
    }

    @SuppressLint("ApplySharedPref") // see wipe()
    private void setOwner(@Nullable String uid) {
        SharedPreferences.Editor editor = context.getSharedPreferences(OWNER_FILE, Context.MODE_PRIVATE).edit();
        if (uid == null) editor.remove(OWNER_KEY); else editor.putString(OWNER_KEY, uid);
        editor.commit();
    }

    private static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        deleteQuietly(file);
    }

    private static void deleteQuietly(File file) {
        if (file.exists() && !file.delete()) file.deleteOnExit();
    }
}
