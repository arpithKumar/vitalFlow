package com.vitalflow.app.ui.vitals;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** How a reading's day is said in Recent logs: "Today", "Yesterday", a weekday, or a date. */
final class ReadingTime {

    enum Day { TODAY, YESTERDAY, THIS_WEEK, EARLIER }

    private ReadingTime() {
    }

    static Day day(LocalDateTime when, LocalDateTime now) {
        long days = ChronoUnit.DAYS.between(when.toLocalDate(), now.toLocalDate());
        if (days <= 0) return Day.TODAY;
        if (days == 1) return Day.YESTERDAY;
        return days < 7 ? Day.THIS_WEEK : Day.EARLIER;
    }
}
