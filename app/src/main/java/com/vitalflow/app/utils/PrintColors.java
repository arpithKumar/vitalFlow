package com.vitalflow.app.utils;

import android.content.Context;
import android.content.res.Configuration;

/** Files people print or share (PDF, Excel) always use the light palette, whatever the phone's theme. */
public final class PrintColors {

    private PrintColors() {
    }

    public static Context light(Context context) {
        Configuration c = new Configuration(context.getResources().getConfiguration());
        c.uiMode = (c.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_NO;
        return context.createConfigurationContext(c);
    }
}
