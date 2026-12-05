package com.copymylife.copymylife.model;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.time.LocalDate;

// Rewards 1.0: one grant of Points and XP. The idempotency key (RewardRules) is unique per user,
// so a check-in or milestone can be recorded only once, even by two requests at the same moment.
// The routine and run are kept as plain ids, without foreign keys, so the history stays when a
// routine or run is deleted.
@Entity
@Table(
        name = "reward_transactions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_reward_transactions_user_key",
                columnNames = {"user_id", "idempotency_key"}
        ),
        indexes = {
                @Index(name = "idx_reward_transactions_user_date", columnList = "user_id, local_date"),
                // Admin Rewards Management: the newest rows, and one reward day across all members.
                @Index(name = "idx_reward_transactions_created", columnList = "created_at"),
                @Index(name = "idx_reward_transactions_local_date", columnList = "local_date")
        }
)
public class RewardTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_reward_transactions_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30)
    private RewardTransactionType type;

    @Column(name = "points_delta", nullable = false)
    private int pointsDelta;

    @Column(name = "xp_delta", nullable = false)
    private int xpDelta;

    // The user's reward day (RewardAccount.timeZone) the grant belongs to.
    @Column(name = "local_date", nullable = false)
    private LocalDate localDate;

    @Column(name = "routine_id")
    private Long routineId;

    @Column(name = "routine_completion_id")
    private Long routineCompletionId;

    // The RewardItem code of a PURCHASE, kept as text so history outlives catalog changes.
    @Column(name = "item_code", length = 40)
    private String itemCode;

    @Column(name = "idempotency_key", nullable = false, length = 100)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RewardTransaction() {
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public RewardTransactionType getType() {
        return type;
    }

    public int getPointsDelta() {
        return pointsDelta;
    }

    public int getXpDelta() {
        return xpDelta;
    }

    public LocalDate getLocalDate() {
        return localDate;
    }

    public Long getRoutineId() {
        return routineId;
    }

    public Long getRoutineCompletionId() {
        return routineCompletionId;
    }

    public String getItemCode() {
        return itemCode;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
