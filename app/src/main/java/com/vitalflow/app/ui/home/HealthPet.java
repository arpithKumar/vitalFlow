package com.vitalflow.app.ui.home;

/** The health companion's mood from today's water and steps. */
enum HealthPet {
    THRIVING("🌟", "Thriving! You're crushing it today!"),
    GROWING("🌱", "Growing steady! Keep up the good work."),
    WILTING("🥀", "Feeling sluggish. Feed me water or steps!");

    final String emoji;
    final String status;

    HealthPet(String emoji, String status) {
        this.emoji = emoji;
        this.status = status;
    }

    static HealthPet of(int waterMl, int goalMl, int steps) {
        float water = goalMl > 0 ? (float) waterMl / goalMl : 0;
        if (water >= 1f || steps >= 8000) return THRIVING;
        if (water >= 0.4f || steps >= 3000) return GROWING;
        return WILTING;
    }
}
