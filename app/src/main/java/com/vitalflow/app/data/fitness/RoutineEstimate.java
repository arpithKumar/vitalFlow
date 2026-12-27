package com.vitalflow.app.data.fitness;

import java.util.List;

/** About how long a routine takes: 40 s a set plus the rest between sets, rounded up to 5 minutes. */
public final class RoutineEstimate {

    static final int SECONDS_A_SET = 40;

    private RoutineEstimate() {
    }

    public static int minutes(List<RoutineStep> steps) {
        int seconds = 0;
        int setsLeft = 0;
        for (RoutineStep s : steps) setsLeft += Math.max(1, s.sets());
        for (RoutineStep s : steps) {
            for (int i = 0; i < Math.max(1, s.sets()); i++) {
                seconds += SECONDS_A_SET;
                if (--setsLeft > 0) seconds += Math.max(0, s.restSeconds());
            }
        }
        if (seconds == 0) return 0;
        int minutes = (seconds + 59) / 60;
        return ((minutes + 4) / 5) * 5;
    }
}
