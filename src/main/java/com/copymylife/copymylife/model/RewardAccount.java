package com.copymylife.copymylife.model;

import com.copymylife.copymylife.service.StreakRules;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.time.LocalDate;

// Rewards 1.0: one user's Points balance and total XP, kept in step with reward_transactions,
// their Smart Streak and Freezes, and the time zone their reward days are counted in. Changed
// only while the user's row is locked (UserRepository.findByEmailForUpdate).
@Entity
@Table(
        name = "reward_accounts",
        check = {
                @CheckConstraint(name = "ck_reward_accounts_points", constraint = "points_balance >= 0"),
                @CheckConstraint(name = "ck_reward_accounts_xp", constraint = "xp_total >= 0"),
                @CheckConstraint(name = "ck_reward_accounts_streak",
                        constraint = "streak_current >= 0 AND streak_best >= streak_current"),
                @CheckConstraint(name = "ck_reward_accounts_freezes", constraint = "freeze_count BETWEEN 0 AND 2")
        }
)
public class RewardAccount {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "user_id", foreignKey = @ForeignKey(name = "fk_reward_accounts_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "points_balance", nullable = false)
    private long pointsBalance;

    // Never spent; decides the Rewards level (RewardRules.level).
    @Column(name = "xp_total", nullable = false)
    private long xpTotal;

    // IANA zone the user's reward days are counted in (RewardService).
    @Column(name = "time_zone", nullable = false, length = 64)
    private String timeZone;

    // When time_zone last changed; it may change again only a day later.
    @Column(name = "zone_changed_at")
    private Instant zoneChangedAt;

    // ---- Smart Streak (StreakService) ----

    @ColumnDefault("0")
    @Column(name = "streak_current", nullable = false)
    private int streakCurrent;

    @ColumnDefault("0")
    @Column(name = "streak_best", nullable = false)
    private int streakBest;

    // Freezes held, at most StreakRules.MAX_FREEZES; one is used up by each protected missed day.
    @ColumnDefault("0")
    @Column(name = "freeze_count", nullable = false)
    private int freezeCount;

    // The first day the Streak counts: days before it are never settled, nor protected.
    @Column(name = "streak_started_on")
    private LocalDate streakStartedOn;

    // The last day settled for good; every day after it is still open.
    @Column(name = "streak_settled_through")
    private LocalDate streakSettledThrough;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RewardAccount() {
    }

    // Creating the account counts as the zone's last change, so it cannot switch right away.
    public RewardAccount(User user, String timeZone, Instant now) {
        this.user = user;
        this.timeZone = timeZone;
        this.zoneChangedAt = now;
        this.createdAt = now;
        this.updatedAt = now;
    }

    // Only gains in Phase 1; ck_reward_accounts_points keeps the balance from going below zero.
    public void add(int points, int xp, Instant now) {
        pointsBalance += points;
        xpTotal += xp;
        updatedAt = now;
    }

    // A purchase. Refused rather than going below zero (ck_reward_accounts_points backs this up).
    public void spend(int points, Instant now) {
        if (points <= 0 || points > pointsBalance) {
            throw new IllegalStateException("Cannot spend " + points + " of " + pointsBalance + " Points");
        }
        pointsBalance -= points;
        updatedAt = now;
    }

    // A bought Streak Freeze. Refused above StreakRules.MAX_FREEZES (ck_reward_accounts_freezes).
    public void addFreeze(Instant now) {
        if (freezeCount >= StreakRules.MAX_FREEZES) {
            throw new IllegalStateException("Already holding " + freezeCount + " Freezes");
        }
        freezeCount++;
        updatedAt = now;
    }

    // An administrator's grant taken back (AdminRewardService). Refused rather than going below
    // zero: Points already spent are never taken back.
    public void takeBack(int points, int xp, Instant now) {
        if (points < 0 || xp < 0 || points > pointsBalance || xp > xpTotal) {
            throw new IllegalStateException("Cannot take back " + points + " Points and " + xp + " XP");
        }
        pointsBalance -= points;
        xpTotal -= xp;
        updatedAt = now;
    }

    // An administrator's gifted Freeze taken back, while it is still held.
    public void removeFreeze(Instant now) {
        if (freezeCount <= 0) {
            throw new IllegalStateException("No Freeze is held");
        }
        freezeCount--;
        updatedAt = now;
    }

    public Long getUserId() {
        return userId;
    }

    public User getUser() {
        return user;
    }

    public long getPointsBalance() {
        return pointsBalance;
    }

    public long getXpTotal() {
        return xpTotal;
    }

    public String getTimeZone() {
        return timeZone;
    }

    public Instant getZoneChangedAt() {
        return zoneChangedAt;
    }

    public void changeTimeZone(String timeZone, Instant now) {
        this.timeZone = timeZone;
        this.zoneChangedAt = now;
        this.updatedAt = now;
    }

    public StreakRules.State streakState() {
        return new StreakRules.State(streakCurrent, streakBest, freezeCount);
    }

    public void applyStreak(StreakRules.State state, Instant now) {
        this.streakCurrent = state.current();
        this.streakBest = state.best();
        this.freezeCount = state.freezes();
        this.updatedAt = now;
    }

    public LocalDate getStreakStartedOn() {
        return streakStartedOn;
    }

    public void startStreak(LocalDate day) {
        this.streakStartedOn = day;
    }

    public LocalDate getStreakSettledThrough() {
        return streakSettledThrough;
    }

    public void settledThrough(LocalDate day) {
        this.streakSettledThrough = day;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
