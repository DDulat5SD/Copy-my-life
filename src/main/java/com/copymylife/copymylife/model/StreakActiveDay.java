package com.copymylife.copymylife.model;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.time.LocalDate;

// Rewards 1.0, Smart Streak: a day of one user that was seen to have a routine planned
// (StreakService.rememberActiveToday). Once written it is never changed or removed, so the day
// is settled as planned (COMPLETED, FROZEN or MISSED, never REST) whatever the schedule says
// later that day; (user_id, local_date) is unique.
@Entity
@Table(
        name = "streak_active_days",
        uniqueConstraints = @UniqueConstraint(name = "uk_streak_active_days_user_date", columnNames = {"user_id", "local_date"})
)
public class StreakActiveDay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_streak_active_days_user"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "local_date", nullable = false)
    private LocalDate localDate;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected StreakActiveDay() {
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public LocalDate getLocalDate() {
        return localDate;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
