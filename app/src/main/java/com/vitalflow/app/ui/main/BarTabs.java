package com.vitalflow.app.ui.main;

import com.vitalflow.app.R;
import com.vitalflow.app.data.account.FocusChoice;

/**
 * The bar's tabs from your focus areas: Home, Meds, Vitals, then Cycle and Fitness when they are on
 * (five tabs with both). With neither, the Health report takes the last place.
 */
public final class BarTabs {

    private BarTabs() {
    }

    public static int[] of(FocusChoice focus) {
        boolean cycle = focus.has(FocusChoice.CYCLE);
        boolean fitness = focus.has(FocusChoice.FITNESS);
        if (cycle && fitness) {
            return new int[]{R.id.homeFragment, R.id.medsFragment, R.id.vitalsFragment, R.id.periodFragment, R.id.fitnessFragment};
        }
        int last = cycle ? R.id.periodFragment : fitness ? R.id.fitnessFragment : R.id.reportFragment;
        return new int[]{R.id.homeFragment, R.id.medsFragment, R.id.vitalsFragment, last};
    }
}
