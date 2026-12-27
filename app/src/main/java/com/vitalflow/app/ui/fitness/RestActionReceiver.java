package com.vitalflow.app.ui.fitness;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The rest timer's notification buttons (+30 s, Skip) and its "rest over" alarm. */
public class RestActionReceiver extends BroadcastReceiver {

    static final String ACTION_PLUS = "com.vitalflow.app.REST_PLUS";
    static final String ACTION_SKIP = "com.vitalflow.app.REST_SKIP";
    static final String ACTION_OVER = "com.vitalflow.app.REST_OVER";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        switch (action) {
            case ACTION_PLUS -> {
                RestTimer.plus30(context);
                RestTimer.away(context, true);
            }
            case ACTION_SKIP -> {
                RestTimer.skip(context);
                RestTimer.away(context, true);
            }
            case ACTION_OVER -> RestTimer.restOver(context);
            default -> { }
        }
    }
}
