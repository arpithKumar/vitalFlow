package com.vitalflow.app.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.vitalflow.app.data.repository.GeminiRepository.VoiceAction;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** Sorting what the AI heard: things to log (checked first) and a question for the chat. */
public class VoiceItemsTest {

    private static VoiceAction a(String action) {
        VoiceAction v = new VoiceAction();
        v.action = action;
        return v;
    }

    private static VoiceAction vital(String type, double v1, double v2) {
        VoiceAction v = a("VITAL");
        v.vital_type = type;
        v.value1 = v1;
        v.value2 = v2;
        return v;
    }

    @Test
    public void question_goesToTheChat_inThePersonsOwnWords() {
        VoiceAction q = a("QUESTION");
        q.question = "how did they sleep";
        VoiceItems items = VoiceItems.of(Collections.singletonList(q), "How did I sleep this week?");
        assertEquals("How did I sleep this week?", items.question);
        assertTrue(items.toLog.isEmpty());
    }

    @Test
    public void mood_keptOnlyFromOneToFive() {
        VoiceAction good = a("MOOD");
        good.mood = 5;
        VoiceAction bad = a("MOOD");
        bad.mood = 9;
        VoiceItems items = VoiceItems.of(Arrays.asList(good, bad), "feeling great");
        assertEquals(1, items.toLog.size());
        assertEquals(5, items.toLog.get(0).mood);
    }

    @Test
    public void readings_checkedLikeTypedOnes() {
        VoiceItems items = VoiceItems.of(Arrays.asList(
                vital("HEART_RATE", 72, 0),
                vital("BLOOD_PRESSURE", 120, 80),
                vital("BLOOD_PRESSURE", 80, 120),   // lower above upper: dropped
                vital("SPO2", 97, 0),
                vital("WEIGHT", 68.5, 0),
                vital("HEART_RATE", 900, 0)), "");   // impossible: dropped
        assertEquals(4, items.toLog.size());
        assertEquals("72", items.toLog.get(0).reading1);
        assertEquals("80", items.toLog.get(1).reading2);
        assertEquals("68.5", items.toLog.get(3).reading1);
    }

    @Test
    public void unknownReadingType_dropped() {
        assertTrue(VoiceItems.of(Collections.singletonList(vital("GLUCOSE", 5, 0)), "").toLog.isEmpty());
    }

    @Test
    public void periodAndOthers_passThrough() {
        VoiceAction water = a("WATER");
        water.amount_ml = 250;
        VoiceItems items = VoiceItems.of(Arrays.asList(a("PERIOD"), water), "");
        assertEquals(2, items.toLog.size());
        assertNull(items.question);
    }

    @Test
    public void areasTurnedOff_areNotLogged_andSaySo() {
        com.vitalflow.app.data.account.FocusChoice waterOnly = com.vitalflow.app.data.account.FocusChoice.parse("");
        VoiceAction water = a("WATER");
        water.amount_ml = 250;
        VoiceItems items = VoiceItems.of(Arrays.asList(a("PERIOD"), a("MEDICATION"), water), "period started, took my pills, a glass of water",
                waterOnly);
        assertEquals(1, items.toLog.size());
        assertEquals("WATER", items.toLog.get(0).action);
        assertEquals(Arrays.asList("Cycle", "Medicines"), items.turnedOff);

        VoiceItems all = VoiceItems.of(Arrays.asList(a("PERIOD"), a("MEDICATION")), "x",
                com.vitalflow.app.data.account.FocusChoice.ALL);
        assertEquals(2, all.toLog.size());
        assertTrue(all.turnedOff.isEmpty());
    }
}
