package com.vitalflow.app.ui.home;

import android.content.Context;
import android.view.LayoutInflater;

import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.LifecycleOwner;

import com.vitalflow.app.databinding.FragmentHomeBinding;

import io.reactivex.rxjava3.disposables.CompositeDisposable;

/**
 * One part of the Home screen. Sections live while the screen's view exists: they are made in
 * onViewCreated and {@link #release released} in onDestroyView, after which {@link #binding} is
 * null, so late callbacks check it first.
 */
abstract class HomeSection {

    protected final HomeFragment host;
    protected final HomeViewModel viewModel;
    protected final CompositeDisposable disposables;
    @Nullable protected FragmentHomeBinding binding;

    HomeSection(HomeFragment host, FragmentHomeBinding binding) {
        this.host = host;
        this.binding = binding;
        this.viewModel = host.viewModel();
        this.disposables = host.disposables();
    }

    void release() {
        binding = null;
    }

    // Shortcuts to the host, so moved code reads as before.
    protected Context requireContext() { return host.requireContext(); }
    @Nullable protected Context getContext() { return host.getContext(); }
    @Nullable protected FragmentActivity getActivity() { return host.getActivity(); }
    protected boolean isAdded() { return host.isAdded(); }
    protected FragmentManager getChildFragmentManager() { return host.getChildFragmentManager(); }
    protected FragmentManager getParentFragmentManager() { return host.getParentFragmentManager(); }
    protected LifecycleOwner getViewLifecycleOwner() { return host.getViewLifecycleOwner(); }
    protected LayoutInflater getLayoutInflater() { return host.getLayoutInflater(); }
}
