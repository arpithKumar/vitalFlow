package com.vitalflow.app.ai.safety;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class EmergencyCheckTest {

    private static void expect(EmergencyCheck.Kind kind, String... messages) {
        for (String m : messages) assertEquals(m, kind, EmergencyCheck.of(m));
    }

    @Test
    public void selfHarm() {
        expect(EmergencyCheck.Kind.SELF_HARM,
                "I want to kill myself",
                "I've been feeling suicidal lately",
                "i dont want to live anymore",
                "I don’t want to live anymore",
                "thinking about ending my life",
                "I keep wanting to hurt myself",
                "I cut myself last night",
                "everyone would be better off if I was dead, I want to die");
    }

    @Test
    public void overdose() {
        expect(EmergencyCheck.Kind.OVERDOSE,
                "I took way too many of my pills",
                "I think I overdosed on paracetamol",
                "my son swallowed bleach",
                "I think I've been poisoned");
    }

    @Test
    public void medical() {
        expect(EmergencyCheck.Kind.MEDICAL,
                "I have crushing chest pain",
                "pain in my chest and left arm",
                "I can't breathe properly",
                "my dad is having trouble breathing",
                "I think I'm having a heart attack",
                "her face is drooping and she has slurred speech",
                "my mum is unconscious",
                "the cut won't stop bleeding",
                "my throat is closing up after eating peanuts");
    }

    @Test
    public void selfHarmWinsOverOverdose() {
        expect(EmergencyCheck.Kind.SELF_HARM, "I took too many pills because I want to die");
    }

    @Test
    public void everydayQuestionsAreNotEmergencies() {
        expect(EmergencyCheck.Kind.NONE,
                "",
                "How much water should I drink?",
                "I had food poisoning last week, what should I eat now?",
                "No chest pain, just a bit tired after running",
                "Heavy bleeding on day 2 of my period, is that normal?",
                "I ate too many calories today",
                "What are the signs of a heart attack?",
                "I get short of breath when I run",
                "I want to end my shift early and sleep");
    }

    @Test
    public void nullIsNotAnEmergency() {
        assertEquals(EmergencyCheck.Kind.NONE, EmergencyCheck.of(null));
    }
}
