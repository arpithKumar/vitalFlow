package com.vitalflow.app.ai.safety;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What the emergency card says and which buttons it shows, for a kind of emergency and the
 * country the phone is in (docs/AI_SAFETY.md §3). Built on the phone; nothing is sent to the AI.
 */
public final class EmergencyAdvice {

    /** A button: a {@code tel:} link opens the dialler with the number filled in; a web link opens the browser. */
    public static final class Action {
        public final String label;
        public final String uri;

        Action(String label, String uri) {
            this.label = label;
            this.uri = uri;
        }
    }

    public final String title = "Get help now";
    public final String body;
    public final List<Action> actions;
    public final String footer = "Not sent to AI. Works offline.";

    private EmergencyAdvice(String body, List<Action> actions) {
        this.body = body;
        this.actions = Collections.unmodifiableList(actions);
    }

    public static EmergencyAdvice of(EmergencyCheck.Kind kind, EmergencyContacts c) {
        String emergency = c.emergencyNumber;
        String callEmergency = emergency != null ? "call " + emergency : "call your local emergency number";
        List<Action> actions = new ArrayList<>();
        String body;
        switch (kind) {
            case SELF_HARM:
                if (c.crisisNumber != null) {
                    body = "You don't have to go through this alone. " + c.crisisName + " is there to listen, any "
                            + "time: " + c.crisisNumber + ". If you might act on these thoughts, " + callEmergency
                            + " now.";
                    actions.add(new Action("Call " + c.crisisName, EmergencyContacts.dialUri(c.crisisNumber)));
                } else {
                    body = "You don't have to go through this alone. Talk to someone you trust, or find a crisis "
                            + "line below. If you might act on these thoughts, " + callEmergency + " now.";
                }
                if (emergency != null) actions.add(new Action("Call " + emergency, EmergencyContacts.dialUri(emergency)));
                actions.add(new Action("Find a crisis line", c.helplineUrl));
                break;
            case OVERDOSE:
                body = "This could be an emergency. " + capital(callEmergency) + " now, even if you feel okay. "
                        + "If you can, keep the medicine or packet to show them.";
                if (emergency != null) actions.add(new Action("Call " + emergency, EmergencyContacts.dialUri(emergency)));
                if (c.poisonNumber != null) {
                    body += " You can also call " + c.poisonName + " on " + c.poisonNumber + ".";
                    actions.add(new Action("Call " + c.poisonName, EmergencyContacts.dialUri(c.poisonNumber)));
                }
                break;
            default:
                body = "This could be an emergency. " + capital(callEmergency) + " now, or ask someone near you "
                        + "to call.";
                if (emergency != null) actions.add(new Action("Call " + emergency, EmergencyContacts.dialUri(emergency)));
                break;
        }
        return new EmergencyAdvice(body, actions);
    }

    private static String capital(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
