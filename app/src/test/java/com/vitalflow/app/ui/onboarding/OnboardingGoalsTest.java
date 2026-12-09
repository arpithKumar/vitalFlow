package com.vitalflow.app.ui.onboarding;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** The goals slide: quick choices, the "Other" water amount, and what is saved. */
public class OnboardingGoalsTest {

    @Test
    public void quickChoices() {
        assertArrayEquals(new int[]{1500, 2000, 2500, 3000}, OnboardingGoals.WATER_CHOICES_ML);
        assertArrayEquals(new int[]{6, 7, 8, 9}, OnboardingGoals.SLEEP_CHOICES_H);
        assertEquals(2000, OnboardingGoals.DEFAULT_WATER_ML);
        assertEquals(8, OnboardingGoals.DEFAULT_SLEEP_H);
    }

    @Test
    public void otherWaterMustBeAReasonableAmount() {
        assertEquals(Integer.valueOf(1800), OnboardingGoals.parseWater("1800"));
        assertEquals(Integer.valueOf(500), OnboardingGoals.parseWater(" 500 "));
        assertEquals(Integer.valueOf(6000), OnboardingGoals.parseWater("6000"));
        assertNull(OnboardingGoals.parseWater("0"));
        assertNull(OnboardingGoals.parseWater("499"));
        assertNull(OnboardingGoals.parseWater("6001"));
        assertNull(OnboardingGoals.parseWater("99999999999"));
        assertNull(OnboardingGoals.parseWater(""));
        assertNull(OnboardingGoals.parseWater(null));
        assertNull(OnboardingGoals.parseWater("2.5"));
    }

    @Test
    public void litresAreShownWithoutTrailingZeros() {
        assertEquals("1.5", OnboardingGoals.litres(1500, java.util.Locale.ENGLISH));
        assertEquals("2", OnboardingGoals.litres(2000, java.util.Locale.ENGLISH));
        assertEquals("2,5", OnboardingGoals.litres(2500, java.util.Locale.GERMANY));
    }

    @Test
    public void nameIsTrimmedAndBlankIsNone() {
        assertEquals("Arpit", OnboardingGoals.cleanName("  Arpit "));
        assertNull(OnboardingGoals.cleanName("   "));
        assertNull(OnboardingGoals.cleanName(null));
    }
}
