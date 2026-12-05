package com.copymylife.copymylife.model;

// Why Points or XP changed (Rewards 1.0). Stored by name in reward_transactions.type; a new name
// needs the column's check constraint widened on existing databases (db/manual/rewards_items.sql,
// db/manual/rewards_admin.sql).
public enum RewardTransactionType {
    // The first authenticated visit of a user-local day: +10 Points.
    CHECK_IN,
    // A run reached 80% of its planned steps: +15 Points, +15 XP.
    ROUTINE_80,
    // A run completed all of its planned steps: another +15 Points, +15 XP (30 in all).
    ROUTINE_100,
    // A shop item bought: minus its price in Points (item_code says which).
    PURCHASE,
    // A Streak Freeze used up automatically to protect a missed planned day: no Points or XP.
    FREEZE_USED,
    // Admin Rewards Management (AdminRewardService): Points or XP an administrator granted one
    // member, with the reason in admin_reward_actions.
    ADMIN_GRANT,
    // An administrator's grant taken back: the same Points or XP, negative.
    ADMIN_CORRECTION,
    // A shop item an administrator gave one member: no Points (item_code says which).
    ADMIN_GIFT,
    // An administrator's gift taken back: the item or Freeze removed, no Points.
    ADMIN_GIFT_REVOKE
}
