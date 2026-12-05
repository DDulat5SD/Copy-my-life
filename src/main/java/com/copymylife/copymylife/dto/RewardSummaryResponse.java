package com.copymylife.copymylife.dto;

import java.time.LocalDate;

// GET /rewards/me. The Rewards level is separate from the Progress level (ProgressResponse), and
// the Smart Streak from the Progress streak. nextLevelXp and xpForNextLevel are null at the
// highest level, where XP keeps growing. todayScheduled follows the schedule as it is now;
// streakStartedOn is null until the user's Rewards account exists.
public record RewardSummaryResponse(
        boolean enabled,
        long pointsBalance,
        long xpTotal,
        int level,
        int maxLevel,
        int levelXp,
        Integer nextLevelXp,
        long xpIntoLevel,
        Integer xpForNextLevel,
        int levelProgressPercent,
        LocalDate today,
        String timeZone,
        boolean checkedInToday,
        // Points earned today (never lowered by purchases), Points spent today, XP earned today.
        long todayPoints,
        long todayPointsSpent,
        long todayXp,
        int routineSlotsUsed,
        int routineSlotsPerDay,
        int streakCurrent,
        int streakBest,
        int freezes,
        int maxFreezes,
        boolean todayScheduled,
        boolean todayStreakEarned,
        LocalDate streakStartedOn,
        // BUG-010: Points administrators added (or took back) today, net; not part of todayPoints.
        long todayAdminPoints
) {
}
