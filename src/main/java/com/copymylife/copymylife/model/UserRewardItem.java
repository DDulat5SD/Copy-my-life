package com.copymylife.copymylife.model;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

// Rewards 1.0: a permanent shop item a member owns. Owned once ((user_id, item_code) is unique),
// kept for good, never sold back. The code and slot are stored as text, not as the RewardItem
// enum, so ownership stays readable even if an item leaves the catalog. At most one item per
// slot is equipped (RewardShopService, under the user's row lock; db/manual/rewards_items.sql
// adds a partial unique index that Hibernate cannot express).
@Entity
@Table(
        name = "user_reward_items",
        uniqueConstraints = @UniqueConstraint(name = "uk_user_reward_items_user_item", columnNames = {"user_id", "item_code"})
)
public class UserRewardItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_user_reward_items_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "item_code", nullable = false, length = 40)
    private String itemCode;

    // RewardItemCategory name of its cosmetic slot.
    @Column(name = "slot", nullable = false, length = 20)
    private String slot;

    @Column(name = "acquired_at", nullable = false)
    private Instant acquiredAt;

    @Column(name = "equipped", nullable = false)
    private boolean equipped;

    protected UserRewardItem() {
    }

    public UserRewardItem(User user, RewardItem item, Instant now) {
        this.user = user;
        this.itemCode = item.code();
        this.slot = item.slot().name();
        this.acquiredAt = now;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getItemCode() {
        return itemCode;
    }

    public String getSlot() {
        return slot;
    }

    public Instant getAcquiredAt() {
        return acquiredAt;
    }

    public boolean isEquipped() {
        return equipped;
    }

    public void setEquipped(boolean equipped) {
        this.equipped = equipped;
    }
}
