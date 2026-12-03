package com.vitalflow.app.ui.home;

/** Part of the day, for the greeting and the hero card's colour. */
enum Greeting {
    MORNING, AFTERNOON, EVENING;

    static Greeting forHour(int hour) {
        if (hour < 12) return MORNING;
        return hour < 17 ? AFTERNOON : EVENING;
    }
}
