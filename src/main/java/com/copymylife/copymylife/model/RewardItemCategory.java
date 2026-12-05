package com.copymylife.copymylife.model;

// What kind of reward a shop item is. Every kind but STREAK_FREEZE is a cosmetic slot: a member
// equips at most one item of each slot at a time.
public enum RewardItemCategory {
    STREAK_FREEZE,
    PROFILE_FRAME,
    BADGE,
    USERNAME_EFFECT,
    // Rewards 2.0: artwork across the top of the member's profile card.
    PROFILE_BACKGROUND,
    THEME
}
