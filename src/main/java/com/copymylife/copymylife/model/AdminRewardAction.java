package com.copymylife.copymylife.model;

import jakarta.persistence.*;

import java.time.Instant;

// Admin Rewards Management: one administrator action on one member's Rewards, kept for good.
// Rows are only ever inserted (AdminRewardActionRepository.insertOnce); db/manual/rewards_admin.sql
// adds a trigger that refuses UPDATE and DELETE. The administrator, the member, the ledger row
// and the corrected action are plain ids without foreign keys, so the history outlives them.
// request_key is the Idempotency-Key the action was sent with: unique, so a repeated or
// simultaneous submission is recorded once. corrects_action_id is unique too: one correction
// per action at most.
@Entity
@Table(
        name = "admin_reward_actions",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_admin_reward_actions_request", columnNames = "request_key"),
                @UniqueConstraint(name = "uk_admin_reward_actions_corrects", columnNames = "corrects_action_id")
        },
        indexes = {
                @Index(name = "idx_admin_reward_actions_target", columnList = "target_user_id, created_at"),
                @Index(name = "idx_admin_reward_actions_admin", columnList = "admin_user_id, created_at"),
                @Index(name = "idx_admin_reward_actions_created", columnList = "created_at")
        },
        check = {
                @CheckConstraint(name = "ck_admin_reward_actions_reason", constraint = "length(btrim(reason)) >= 5"),
                @CheckConstraint(name = "ck_admin_reward_actions_amounts",
                        constraint = "(action_type = 'GRANT_POINTS' AND points_delta > 0 AND xp_delta = 0 AND item_code IS NULL)"
                                + " OR (action_type = 'GRANT_XP' AND xp_delta > 0 AND points_delta = 0 AND item_code IS NULL)"
                                + " OR (action_type = 'GIFT_ITEM' AND points_delta = 0 AND xp_delta = 0 AND item_code IS NOT NULL)"
                                + " OR (action_type = 'CORRECTION' AND points_delta <= 0 AND xp_delta <= 0"
                                + " AND corrects_action_id IS NOT NULL)")
        }
)
public class AdminRewardAction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "admin_user_id", nullable = false)
    private Long adminUserId;

    @Column(name = "target_user_id", nullable = false)
    private Long targetUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 20)
    private AdminRewardActionType actionType;

    @Column(name = "points_delta", nullable = false)
    private int pointsDelta;

    @Column(name = "xp_delta", nullable = false)
    private int xpDelta;

    @Column(name = "item_code", length = 40)
    private String itemCode;

    @Column(name = "reason", nullable = false, length = 300)
    private String reason;

    @Column(name = "request_key", nullable = false, length = 64)
    private String requestKey;

    // The reward_transactions row this action wrote.
    @Column(name = "transaction_id")
    private Long transactionId;

    @Column(name = "corrects_action_id")
    private Long correctsActionId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AdminRewardAction() {
    }

    public Long getId() {
        return id;
    }

    public Long getAdminUserId() {
        return adminUserId;
    }

    public Long getTargetUserId() {
        return targetUserId;
    }

    public AdminRewardActionType getActionType() {
        return actionType;
    }

    public int getPointsDelta() {
        return pointsDelta;
    }

    public int getXpDelta() {
        return xpDelta;
    }

    public String getItemCode() {
        return itemCode;
    }

    public String getReason() {
        return reason;
    }

    public String getRequestKey() {
        return requestKey;
    }

    public Long getTransactionId() {
        return transactionId;
    }

    public Long getCorrectsActionId() {
        return correctsActionId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
