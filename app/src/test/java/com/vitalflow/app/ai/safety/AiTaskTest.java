package com.vitalflow.app.ai.safety;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.EnumSet;
import java.util.Set;

public class AiTaskTest {

    /** Only what the person asks for shows "you're offline"; what a screen fetches on its own stays quiet. */
    @Test
    public void startedByUser_onlyForRequestsThePersonMakes() {
        Set<AiTask> byUser = EnumSet.noneOf(AiTask.class);
        for (AiTask task : AiTask.values()) {
            if (task.isStartedByUser()) byUser.add(task);
        }
        assertEquals(EnumSet.of(AiTask.CHAT, AiTask.FOOD_PHOTO, AiTask.LABEL_SCAN,
                AiTask.VOICE_LOG, AiTask.INTERACTION_CHECK, AiTask.FITNESS_COACH), byUser);
    }
}
