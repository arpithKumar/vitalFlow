package com.vitalflow.app.data.people;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.MainThread;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import dagger.hilt.android.qualifiers.ApplicationContext;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Whose data the screens show: you ({@link Person#YOU}) or someone you added. Tapping a person on
 * Home switches every tab. Kept across restarts; with nobody added it is always you.
 */
@Singleton
public class CurrentPerson {

    private static final String PREFS = "vital_prefs";
    private static final String KEY = "current_person";

    private final SharedPreferences prefs;
    private final MutableLiveData<String> id;

    @Inject
    public CurrentPerson(@ApplicationContext Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        id = new MutableLiveData<>(prefs.getString(KEY, Person.YOU));
    }

    public LiveData<String> id() {
        return id;
    }

    public String get() {
        String value = id.getValue();
        return value == null ? Person.YOU : value;
    }

    public boolean isYou() {
        return get().isEmpty();
    }

    @MainThread
    public void set(String personId) {
        String value = personId == null ? Person.YOU : personId;
        prefs.edit().putString(KEY, value).apply();
        if (!value.equals(id.getValue())) id.setValue(value);
    }

    /** Back to you, from any thread (for example when the person shown was removed). */
    public void reset() {
        prefs.edit().putString(KEY, Person.YOU).apply();
        id.postValue(Person.YOU);
    }
}
