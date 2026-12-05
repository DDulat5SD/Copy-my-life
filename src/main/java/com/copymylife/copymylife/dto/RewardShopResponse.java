package com.copymylife.copymylife.dto;

import java.util.List;

// GET /rewards/shop: every catalog item, locked ones included, with what the signed-in member
// may do with it. The server decides everything again on purchase; these flags only inform.
// blockedReason is null when canPurchase is true, else REWARDS_OFF, NOT_A_MEMBER, LOCKED,
// OWNED, FREEZE_LIMIT or NOT_ENOUGH_POINTS (in that order of precedence).
// Rewards 2.0 added xpTotal, each item's rarity (COMMON, RARE, EPIC or LEGENDARY) and
// xpToUnlock, the XP still needed to reach its level (0 once reached).
public record RewardShopResponse(
        boolean enabled,
        int catalogVersion,
        long pointsBalance,
        int level,
        int freezes,
        int maxFreezes,
        List<Item> items,
        long xpTotal
) {

    public record Item(
            String code,
            String name,
            String description,
            String category,
            String slot,
            boolean permanent,
            int price,
            int requiredLevel,
            String preview,
            boolean unlocked,
            boolean owned,
            boolean equipped,
            boolean affordable,
            boolean canPurchase,
            String blockedReason,
            String rarity,
            long xpToUnlock
    ) {
    }
}
