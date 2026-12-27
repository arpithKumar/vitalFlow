package com.vitalflow.app.data.fitness;

import androidx.annotation.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The routine to suggest next: one never done (oldest first), else the one done longest ago. */
public final class Rotation {

    private Rotation() {
    }

    @Nullable
    public static Routine next(List<Routine> routines, List<Workout> workouts) {
        Map<String, Long> last = new HashMap<>();
        for (Workout w : workouts) {
            if (w.routineId != null && !w.isGoing()) last.merge(w.routineId, w.startedAt, Math::max);
        }
        Routine pick = null;
        long pickAt = Long.MAX_VALUE;
        for (Routine r : routines) {
            long at = last.getOrDefault(r.id, Long.MIN_VALUE);
            if (pick == null || at < pickAt || (at == pickAt && r.createdAt < pick.createdAt)) {
                pick = r;
                pickAt = at;
            }
        }
        return pick;
    }

    /** When each routine was last done (ms), for "last Fri". */
    public static Map<String, Long> lastDone(List<Workout> workouts) {
        Map<String, Long> last = new HashMap<>();
        for (Workout w : workouts) {
            if (w.routineId != null && !w.isGoing()) last.merge(w.routineId, w.startedAt, Math::max);
        }
        return last;
    }
}
