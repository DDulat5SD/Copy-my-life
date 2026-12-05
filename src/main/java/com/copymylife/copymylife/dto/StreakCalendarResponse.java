package com.copymylife.copymylife.dto;

import java.time.LocalDate;
import java.util.List;

// GET /rewards/streak. Each day's status is COMPLETED, REST, MISSED or FROZEN once settled;
// otherwise TODAY, UPCOMING (both with scheduled by the schedule as it is now), NOT_TRACKED
// (before the Streak started) or UNSETTLED (over, while Rewards is switched off).
public record StreakCalendarResponse(
        LocalDate today,
        int streakCurrent,
        int streakBest,
        int freezes,
        List<Day> days
) {

    public record Day(LocalDate date, String status, Boolean scheduled) {
    }
}
