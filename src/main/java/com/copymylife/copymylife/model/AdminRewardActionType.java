package com.copymylife.copymylife.model;

// What an administrator did to one member's Rewards (admin_reward_actions.action_type).
public enum AdminRewardActionType {
    GRANT_POINTS,
    GRANT_XP,
    GIFT_ITEM,
    // Takes back one earlier GRANT_POINTS, GRANT_XP or GIFT_ITEM (corrects_action_id).
    CORRECTION
}
