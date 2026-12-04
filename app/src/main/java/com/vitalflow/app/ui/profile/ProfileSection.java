package com.vitalflow.app.ui.profile;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.LifecycleOwner;

import com.vitalflow.app.databinding.FragmentProfileBinding;

import io.reactivex.rxjava3.disposables.CompositeDisposable;

/**
 * One part of the Settings screen. Made in onViewCreated and {@link #release released} in
 * onDestroyView, after which {@link #binding} is null, so late callbacks check it first.
 */
abstract class ProfileSection {

    protected final ProfileFragment host;
    /** The app's settings file ("vital_prefs"). */
    protected final SharedPreferences prefs;
    protected final CompositeDisposable disposables;
    @Nullable protected FragmentProfileBinding binding;

    ProfileSection(ProfileFragment host, FragmentProfileBinding binding) {
        this.host = host;
        this.binding = binding;
        this.prefs = host.prefs();
        this.disposables = host.disposables();
    }

    void release() {
        binding = null;
    }

    // Shortcuts to the host, so moved code reads as before.
    protected Context requireContext() { return host.requireContext(); }
    @Nullable protected Context getContext() { return host.getContext(); }
    protected String getString(int res, Object... args) { return host.getString(res, args); }
    protected FragmentManager getChildFragmentManager() { return host.getChildFragmentManager(); }
    protected FragmentManager getParentFragmentManager() { return host.getParentFragmentManager(); }
    protected LifecycleOwner getViewLifecycleOwner() { return host.getViewLifecycleOwner(); }
}
