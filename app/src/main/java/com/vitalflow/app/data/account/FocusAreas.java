package com.vitalflow.app.data.account;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

/**
 * The person's focus areas ({@link FocusChoice}), in vital_prefs {@code focus_areas} (backed up
 * with the other settings). Screens observe {@link #choice()}; workers, receivers and widgets read
 * {@link #read(Context)}. A restore or another screen changing it is picked up at once.
 */
@Singleton
public class FocusAreas {

    public static final String PREFS = "vital_prefs";
    public static final String KEY = "focus_areas";
    /** The one-time "Choose your focus" sheet was shown (people who used the app before). */
    public static final String KEY_ASKED = "focus_areas_asked";
    /** The one-time "New: Fitness" offer was answered (or a choice was saved with Fitness listed). */
    public static final String KEY_FITNESS_ASKED = "focus_fitness_asked";

    private final SharedPreferences prefs;
    private final MutableLiveData<FocusChoice> choice;
    // Kept as a field: SharedPreferences holds listeners weakly.
    private final SharedPreferences.OnSharedPreferenceChangeListener listener;

    @Inject
    public FocusAreas(@ApplicationContext Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        choice = new MutableLiveData<>(FocusChoice.parse(prefs.getString(KEY, null)));
        listener = (p, key) -> {
            if (key == null || KEY.equals(key)) choice.postValue(FocusChoice.parse(p.getString(KEY, null)));
        };
        prefs.registerOnSharedPreferenceChangeListener(listener);
    }

    public static FocusChoice read(Context context) {
        return FocusChoice.parse(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null));
    }

    public LiveData<FocusChoice> choice() {
        return choice;
    }

    public FocusChoice get() {
        FocusChoice value = choice.getValue();
        return value == null ? FocusChoice.ALL : value;
    }

    public void save(FocusChoice next) {
        prefs.edit().putString(KEY, next.stored()).putBoolean(KEY_ASKED, true).putBoolean(KEY_FITNESS_ASKED, true).apply();
        choice.setValue(next);
    }

    /** Asked once: true for people who used the app before focus areas and haven't chosen. */
    public boolean shouldAsk() {
        return !prefs.contains(KEY) && !prefs.getBoolean(KEY_ASKED, false);
    }

    /** "Keep everything on" or ✕ on the one-time sheet: nothing changes, never asked again. */
    /** Show the "New: Fitness" sheet now (a choice made before Fitness, not yet answered). */
    public boolean shouldOfferFitness() {
        return get().offerFitness(prefs.getBoolean(KEY_FITNESS_ASKED, false));
    }

    public void fitnessAnswered() {
        prefs.edit().putBoolean(KEY_FITNESS_ASKED, true).apply();
    }

    public void keepEverything() {
        prefs.edit().putBoolean(KEY_ASKED, true).apply();
    }
}
