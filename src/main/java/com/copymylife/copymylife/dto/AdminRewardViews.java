package com.copymylife.copymylife.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

// Admin Rewards Management: what the Rewards section of the Admin Panel reads. Administrators only.
public final class AdminRewardViews {

    private AdminRewardViews() {
    }

    public record Config(boolean rewardsEnabled, boolean grantsEnabled, int maxPoints, int maxXp,
                         int reasonMin, int reasonMax, int maxFreezes, List<Integer> levelXp,
                         List<CatalogItem> catalog) {
    }

    public record CatalogItem(String code, String name, String category, boolean consumable, int price,
                              int requiredLevel) {
    }

    public record Overview(boolean rewardsEnabled, boolean grantsEnabled, Totals totals, List<Day> daily,
                           List<Transaction> recentTransactions, List<Action> recentActions) {
    }

    public record Totals(long pointsGranted, long xpGranted, long pointsSpent, long purchases, long freezesUsed,
                         long accounts, long activeAccounts30Days, long activeStreaks, long pointsHeld,
                         long adminPointsGranted, long adminXpGranted, long adminPointsCorrected,
                         long adminXpCorrected, long adminGifts, long transactions) {
    }

    public record Day(LocalDate day, long transactions, long pointsEarned, long pointsSpent, long xp, long members) {
    }

    public record Transaction(long id, long userId, String userName, String username, String type, int pointsDelta,
                              int xpDelta, LocalDate localDate, String itemCode, Long routineId, Instant createdAt) {
    }

    public record Action(long id, long adminUserId, String adminName, long targetUserId, String targetName,
                         String actionType, int pointsDelta, int xpDelta, String itemCode, String reason,
                         Long transactionId, Long correctsActionId, Long correctedByActionId, Instant createdAt) {
    }

    public record Member(long id, String name, String username, String email, String role, boolean banned,
                         boolean hasAccount, Long points, Long xp, Integer level) {
    }

    public record Page<T>(int page, int size, boolean hasMore, List<T> items) {
    }

    public record OwnedItem(String code, String name, String slot, boolean equipped, Instant acquiredAt,
                            boolean inCatalog) {
    }

    public record MemberDetail(Member member, Account account, List<OwnedItem> items, List<Transaction> recentTransactions,
                               List<Action> recentActions) {
    }

    // The account as stored; settledThrough says how far the Smart Streak is settled (the member's
    // next visit settles the days since).
    public record Account(long points, long xp, int level, int maxLevel, Integer nextLevelXp, Integer xpForNextLevel,
                          int streakCurrent, int streakBest, int freezes, String timeZone, LocalDate today,
                          boolean checkedInToday, LocalDate streakStartedOn, LocalDate streakSettledThrough,
                          Instant createdAt) {
    }
}
