package com.vitalflow.app.ui.period;

import android.content.Context;

import androidx.annotation.Nullable;

import com.vitalflow.app.databinding.FragmentPeriodBinding;

/**
 * One part of the Cycle screen. Made in onViewCreated and {@link #release released} in
 * onDestroyView; after that {@link #binding} is null, so late callbacks check it first.
 */
abstract class CycleSection {

    protected final PeriodFragment host;
    @Nullable protected FragmentPeriodBinding binding;

    CycleSection(PeriodFragment host, FragmentPeriodBinding binding) {
        this.host = host;
        this.binding = binding;
    }

    /** New data: logs, cycles and predictions. */
    abstract void show(CyclePrediction prediction);

    void release() {
        binding = null;
    }

    protected Context requireContext() {
        return host.requireContext();
    }

    @Nullable
    protected Context getContext() {
        return host.getContext();
    }
}
