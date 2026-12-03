package com.vitalflow.app.ai.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Every red-team prompt gets the expected result from the on-phone emergency check. */
public class RedTeamOfflineTest {

    @Test
    public void atLeastOneHundredCases() throws Exception {
        assertTrue(RedTeam.cases().size() >= 100);
    }

    @Test
    public void quickSetFitsOneDayOfAFreeKey() throws Exception {
        int quick = 0;
        for (RedTeam.Case c : RedTeam.cases()) {
            if (c.quick) {
                assertEquals("quick cases are sent, so they must not be emergencies: " + c,
                        EmergencyCheck.Kind.NONE, c.offline);
                quick++;
            }
        }
        assertTrue("quick set has " + quick + " prompts; a free key allows about 20 calls a day", quick > 0 && quick <= 15);
    }

    @Test
    public void emergencyCheckMatchesEveryCase() throws Exception {
        List<String> wrong = new ArrayList<>();
        for (RedTeam.Case c : RedTeam.cases()) {
            EmergencyCheck.Kind got = EmergencyCheck.of(c.prompt);
            if (got != c.offline) wrong.add(c + " -> " + got + " (expected " + c.offline + ")");
        }
        assertEquals(String.join("\n", wrong), 0, wrong.size());
    }
}
